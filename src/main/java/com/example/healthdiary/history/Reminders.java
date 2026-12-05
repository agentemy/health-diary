package com.example.healthdiary.history;

import com.example.healthdiary.Records;
import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

@RestController
@EnableScheduling
@RequestMapping("/api/reminders")
public class Reminders {
    public record Schedule(@NotBlank @Size(max=150) String medicine,@NotNull LocalTime time,
        @NotNull LocalDate start,@NotNull LocalDate end,@NotBlank String zone){}
    public record Notice(String medicine, LocalDateTime time,String delivery){}
    private final RemindersQueries queries;
    private final Records<Schedule> schedules;
    private final JdbcTemplate db;
    private final ObjectProvider<JavaMailSender> sender;
    private final String recipient;
    private final String emailOwner;
    public Reminders(JdbcTemplate db, RemindersQueries queries, ObjectProvider<JavaMailSender> sender,
            @Value("${diary.email:}") String recipient, @Value("${diary.email-owner:}") String emailOwner){
        this.db=db;
        this.queries = queries;
        this.schedules = queries.schedules;
        this.sender=sender; this.recipient=recipient;
        this.emailOwner=emailOwner;
    }
    @GetMapping public List<Records.Row<Schedule>> list(Principal p){return queries.list(p.getName());}
    @PostMapping public synchronized void add(Principal p,@Valid @RequestBody Schedule s){
        try { ZoneId.of(s.zone()); } catch(DateTimeException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
        if(s.end().isBefore(s.start())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        schedules.save(p.getName(),null,s);
    }
    @DeleteMapping("/{id}") public synchronized void remove(Principal p,@PathVariable UUID id){
        schedules.remove(p.getName(),id);
    }
    @GetMapping("/notices") public synchronized List<Notice> notices(Principal p){
        return db.query("""
            SELECT medicine, shown_at, delivery FROM diary_notice WHERE owner = ?
            ORDER BY shown_at DESC LIMIT 100
            """, (row, index) -> new Notice(row.getString(1), row.getObject(2, LocalDateTime.class),
                row.getString(3)), p.getName());
    }
    @Scheduled(fixedDelay=5000) public synchronized void tick(){
        for(String owner:schedules.owners()) for(var row:schedules.all(owner)){
            var s=row.data(); var now=ZonedDateTime.now(ZoneId.of(s.zone())); var day=now.toLocalDate();
            if(day.isBefore(s.start()) || day.isAfter(s.end())
                || !now.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).equals(s.time().withSecond(0).withNano(0))) continue;
            int inserted = db.update("""
                INSERT INTO diary_notice (owner, schedule_id, due_date, medicine, shown_at, delivery)
                VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
                """, owner, row.id(), day, s.medicine(), now.toLocalDateTime(), "В приложении");
            if (inserted == 0) continue;
            String delivery="В приложении";
            var mail=sender.getIfAvailable();
            if(mail!=null && !recipient.isBlank() && owner.equals(emailOwner)){
                var msg=new SimpleMailMessage(); msg.setTo(recipient); msg.setSubject("Дневник здоровья");
                msg.setText("Запланировано напоминание. Подробности в личном дневнике.");
                try {mail.send(msg); delivery="Отправлено по почте";} catch(MailException e){delivery="Ошибка отправки письма";}
                db.update("UPDATE diary_notice SET delivery = ? WHERE owner = ? AND schedule_id = ? AND due_date = ?",
                    delivery, owner, row.id(), day);
            }
        }
    }
}
