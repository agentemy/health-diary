package com.example.healthdiary.notifications.api;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record ReminderDue(String owner, UUID scheduleId, LocalDate date, String medicine,
                          LocalDateTime shownAt, Source source) {
    public enum Source { MEDICATION_SCHEDULE, PLANNED_ACTIVITY }

    public ReminderDue(String owner, UUID scheduleId, LocalDate date, String medicine, LocalDateTime shownAt) {
        this(owner, scheduleId, date, medicine, shownAt, Source.MEDICATION_SCHEDULE);
    }

    public boolean includeDetailsInEmail() {
        return source == Source.PLANNED_ACTIVITY;
    }
}
