package com.example.healthdiary.history;

interface NotificationChannel {
    NotificationPreferences.Channel channel();

    String initialStatus();

    String deliver(ReminderDue event);
}
