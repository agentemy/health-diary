package com.example.healthdiary.notifications;

import com.example.healthdiary.notifications.api.ReminderDue;
interface NotificationChannel {
    NotificationPreferences.Channel channel();

    String initialStatus();

    String deliver(ReminderDue event, String address);
}
