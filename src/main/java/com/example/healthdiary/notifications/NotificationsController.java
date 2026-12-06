package com.example.healthdiary.notifications;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/reminders")
class NotificationsController {
    private final NotificationPreferences preferences;
    private final ReminderNotifications notifications;

    NotificationsController(NotificationPreferences preferences, ReminderNotifications notifications) {
        this.preferences = preferences;
        this.notifications = notifications;
    }

    @GetMapping("/channel")
    NotificationPreferences.Preference channel(Principal user) {
        return preferences.forOwner(user.getName());
    }

    @PutMapping("/channel")
    NotificationPreferences.Preference save(Principal user, @Valid @RequestBody NotificationPreferences.Selection selection) {
        try {
            return preferences.save(user.getName(), selection);
        } catch (IllegalArgumentException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage(), error);
        }
    }

    @GetMapping("/notices")
    List<ReminderNotifications.Notice> notices(Principal user) {
        return notifications.latest(user.getName());
    }
}
