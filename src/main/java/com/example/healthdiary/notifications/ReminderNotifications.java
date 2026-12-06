package com.example.healthdiary.notifications;

import com.example.healthdiary.notifications.api.ReminderDue;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;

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

    record Notice(String medicine, LocalDateTime time, String delivery) {}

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
        var preference = preferences.forOwner(owner);
        var channel = channels.stream().filter(candidate -> candidate.channel() == preference.effectiveChannel())
            .findFirst().orElseThrow();
        String initialStatus = channel.initialStatus();
        String source = switch (event.source()) {
            case MEDICATION_SCHEDULE -> """
                SELECT owner, id, ?, ?, ?, ?, id, NULL FROM diary_medication_schedule
                WHERE owner = ? AND id = ? FOR KEY SHARE
                """;
            case PLANNED_ACTIVITY -> """
                SELECT owner, id, ?, ?, ?, ?, NULL, id FROM diary_planned_activity
                WHERE owner = ? AND id = ? FOR KEY SHARE
                """;
        };
        int inserted = db.update("""
            INSERT INTO diary_notice (owner, schedule_id, due_date, medicine, shown_at, delivery,
                                      medication_schedule_id, planned_activity_id)
            """ + source + "ON CONFLICT DO NOTHING", day, event.medicine(), event.shownAt(), initialStatus,
            owner, event.scheduleId());
        if (inserted == 0) return;
        String delivery = channel.deliver(event, preference.address());
        if (!initialStatus.equals(delivery)) {
            db.update("UPDATE diary_notice SET delivery = ? WHERE owner = ? AND schedule_id = ? AND due_date = ?",
                delivery, owner, event.scheduleId(), day);
        }
    }
}
