package com.example.healthdiary.notifications.api;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record ReminderDue(String owner, UUID scheduleId, LocalDate date, String medicine,
                          LocalDateTime shownAt, boolean includeDetailsInEmail) {
    public ReminderDue(String owner, UUID scheduleId, LocalDate date, String medicine, LocalDateTime shownAt) {
        this(owner, scheduleId, date, medicine, shownAt, false);
    }
}
