package com.example.healthdiary.notifications;

import com.example.healthdiary.notifications.api.ReminderDue;
import org.springframework.stereotype.Component;

@Component
class WebsiteNotificationChannel implements NotificationChannel {
    @Override
    public NotificationPreferences.Channel channel() {
        return NotificationPreferences.Channel.WEBSITE;
    }

    @Override
    public String initialStatus() {
        return "В приложении";
    }

    @Override
    public String deliver(ReminderDue event, String address) {
        // The persisted notice is read by the website.
        return initialStatus();
    }
}
