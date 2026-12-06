package com.example.healthdiary.notifications;

import com.example.healthdiary.notifications.api.ReminderDue;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class EmailNotificationChannel implements NotificationChannel {
    private final ObjectProvider<JavaMailSender> sender;
    private final String recipient;
    private final String owner;
    private final String from;

    EmailNotificationChannel(ObjectProvider<JavaMailSender> sender,
            @Value("${diary.email:}") String recipient,
            @Value("${diary.email-owner:}") String owner,
            @Value("${diary.email-from:${spring.mail.username:}}") String from) {
        this.sender = sender;
        this.recipient = recipient;
        this.owner = owner;
        this.from = from;
    }

    @Override
    public NotificationPreferences.Channel channel() {
        return NotificationPreferences.Channel.EMAIL;
    }

    String defaultAddressFor(String username) {
        return owner.equals(username) ? recipient : "";
    }

    boolean smtpConfigured() {
        return sender.getIfAvailable() != null;
    }

    @Override
    public String initialStatus() {
        return "Ожидает отправки по почте";
    }

    @Override
    public String deliver(ReminderDue event, String address) {
        var message = new SimpleMailMessage();
        if (!from.isBlank()) message.setFrom(from);
        message.setTo(address);
        message.setSubject("Дневник здоровья");
        message.setText(event.includeDetailsInEmail() ? event.medicine()
            : "Запланировано напоминание. Подробности в личном дневнике.");
        try {
            sender.getObject().send(message);
            return "Отправлено по почте";
        } catch (MailException failure) {
            return "Ошибка отправки письма";
        }
    }
}
