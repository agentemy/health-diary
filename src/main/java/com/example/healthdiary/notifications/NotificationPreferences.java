package com.example.healthdiary.notifications;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class NotificationPreferences {
    enum Channel { WEBSITE, EMAIL }

    record Preference(Channel channel, String address, boolean smtpConfigured) {
        Channel effectiveChannel() {
            return smtpConfigured && !address.isBlank() ? channel : Channel.WEBSITE;
        }
    }
    record Selection(Channel channel, @Email @Size(max=254) String address) {}

    private final JdbcTemplate db;
    private final EmailNotificationChannel email;

    NotificationPreferences(JdbcTemplate db, EmailNotificationChannel email) {
        this.db = db;
        this.email = email;
    }

    Preference save(String owner, Selection selection) {
        String address = selection.address() == null ? "" : selection.address();
        if (selection.channel() == null || selection.channel() == Channel.EMAIL && address.isBlank()) {
            throw new IllegalArgumentException("Invalid notification channel or email address");
        }
        db.update("""
            INSERT INTO diary_notification_preference (owner, channel, email_address) VALUES (?, ?, ?)
            ON CONFLICT (owner) DO UPDATE SET channel = EXCLUDED.channel, email_address = EXCLUDED.email_address
            """, owner, selection.channel().name(), address);
        return forOwner(owner);
    }

    Preference forOwner(String owner) {
        String defaultAddress = email.defaultAddressFor(owner);
        boolean smtpConfigured = email.smtpConfigured();
        return db.query("""
            SELECT channel, email_address FROM diary_notification_preference WHERE owner = ?
            """, (row, index) -> {
                String address = row.getString(2);
                return new Preference(Channel.valueOf(row.getString(1)),
                    address == null ? defaultAddress : address, smtpConfigured);
            }, owner).stream().findFirst().orElseGet(() -> new Preference(
                smtpConfigured && !defaultAddress.isBlank() ? Channel.EMAIL : Channel.WEBSITE,
                defaultAddress, smtpConfigured));
    }
}
