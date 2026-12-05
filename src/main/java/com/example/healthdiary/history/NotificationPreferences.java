package com.example.healthdiary.history;

import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/reminders/channel")
class NotificationPreferences {
    enum Channel { WEBSITE, EMAIL }

    record Preference(Channel channel, boolean emailAvailable) {}
    record Selection(Channel channel) {}

    private final JdbcTemplate db;
    private final EmailNotificationChannel email;

    NotificationPreferences(JdbcTemplate db, EmailNotificationChannel email) {
        this.db = db;
        this.email = email;
    }

    @GetMapping
    Preference get(Principal user) {
        return forOwner(user.getName());
    }

    @PutMapping
    Preference save(Principal user, @RequestBody Selection selection) {
        String owner = user.getName();
        if (selection.channel() == null || selection.channel() == Channel.EMAIL && !email.availableFor(owner)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        db.update("""
            INSERT INTO diary_notification_preference (owner, channel) VALUES (?, ?)
            ON CONFLICT (owner) DO UPDATE SET channel = EXCLUDED.channel
            """, owner, selection.channel().name());
        return forOwner(owner);
    }

    Preference forOwner(String owner) {
        if (!email.availableFor(owner)) return new Preference(Channel.WEBSITE, false);
        Channel selected = db.queryForList(
            "SELECT channel FROM diary_notification_preference WHERE owner = ?", String.class, owner)
            .stream().findFirst().map(Channel::valueOf).orElse(Channel.EMAIL);
        return new Preference(selected, true);
    }
}
