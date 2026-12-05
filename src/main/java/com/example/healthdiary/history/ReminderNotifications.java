package com.example.healthdiary.history;

import com.example.healthdiary.history.Reminders.Notice;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class ReminderNotifications {
    private final JdbcTemplate db;
    private final List<NotificationChannel> channels;
    private final NotificationPreferences preferences;

    ReminderNotifications(JdbcTemplate db, List<NotificationChannel> channels, NotificationPreferences preferences) {
        this.db = db;
        this.channels = channels;
        this.preferences = preferences;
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
        var selected = preferences.forOwner(owner).channel();
        var channel = channels.stream().filter(candidate -> candidate.channel() == selected)
            .findFirst().orElseThrow();
        String initialStatus = channel.initialStatus();
        int inserted = db.update("""
            INSERT INTO diary_notice (owner, schedule_id, due_date, medicine, shown_at, delivery)
            VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
            """, owner, event.scheduleId(), day, event.medicine(), event.shownAt(), initialStatus);
        if (inserted == 0) return;
        String delivery = channel.deliver(event);
        if (!initialStatus.equals(delivery)) {
            db.update("UPDATE diary_notice SET delivery = ? WHERE owner = ? AND schedule_id = ? AND due_date = ?",
                delivery, owner, event.scheduleId(), day);
        }
    }
}
