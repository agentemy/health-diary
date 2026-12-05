package com.example.healthdiary.history;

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
    public String deliver(ReminderDue event) {
        // The persisted notice is read by the website.
        return initialStatus();
    }
}
