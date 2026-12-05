package com.example.healthdiary.history;

import com.example.healthdiary.history.Reminders.Notice;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
class ReminderNotifications {
    private final JdbcTemplate db;
    private final ObjectProvider<JavaMailSender> sender;
    private final String recipient;
    private final String emailOwner;

    ReminderNotifications(JdbcTemplate db, ObjectProvider<JavaMailSender> sender,
            @Value("${diary.email:}") String recipient, @Value("${diary.email-owner:}") String emailOwner) {
        this.db = db;
        this.sender = sender;
        this.recipient = recipient;
        this.emailOwner = emailOwner;
    }

    List<Notice> latest(String owner) {
        return db.query("""
            SELECT medicine, shown_at, delivery FROM diary_notice WHERE owner = ?
            ORDER BY shown_at DESC LIMIT 100
            """, (row, index) -> new Notice(row.getString(1), row.getObject(2, LocalDateTime.class),
                row.getString(3)), owner);
    }

    @EventListener
    void onReminderDue(ReminderDue event) {
        String owner = event.owner();
        var day = event.date();
        int inserted = db.update("""
            INSERT INTO diary_notice (owner, schedule_id, due_date, medicine, shown_at, delivery)
            VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
            """, owner, event.scheduleId(), day, event.medicine(), event.shownAt(), "В приложении");
        if (inserted == 0) return;
        String delivery="В приложении";
        var mail=sender.getIfAvailable();
        if(mail!=null && !recipient.isBlank() && owner.equals(emailOwner)){
            var msg=new SimpleMailMessage(); msg.setTo(recipient); msg.setSubject("Дневник здоровья");
            msg.setText("Запланировано напоминание. Подробности в личном дневнике.");
            try {mail.send(msg); delivery="Отправлено по почте";} catch(MailException e){delivery="Ошибка отправки письма";}
            db.update("UPDATE diary_notice SET delivery = ? WHERE owner = ? AND schedule_id = ? AND due_date = ?",
                delivery, owner, event.scheduleId(), day);
        }
    }
}
