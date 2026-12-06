package com.example.healthdiary.monitoring.domain;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;

public record PlannedActivity(Activity activity, LocalDateTime time, String zone, String title, Integer calories) {
    private static final Duration REMINDER_LEAD = Duration.ofHours(2);
    public static final int MAX_CALORIES = 20000;

    public enum Activity {
        DOCTOR("Приём у врача"), RUNNING("Бег"), GYM("Занятие в спортзале"),
        SWIMMING("Плавание"), OTHER("Тренировка");

        private final String label;

        Activity(String label) {
            this.label = label;
        }
    }

    public PlannedActivity {
        Objects.requireNonNull(activity, "Activity is required");
        Objects.requireNonNull(time, "Time is required");
        try {
            ZoneId.of(zone);
        } catch (DateTimeException error) {
            throw new IllegalArgumentException("Invalid time zone", error);
        }
        if (calories != null && (activity == Activity.DOCTOR || calories < 1 || calories > MAX_CALORIES)) {
            throw new IllegalArgumentException("Invalid workout calories");
        }
    }

    public void validateAt(Instant now) {
        if (calories != null && startsAt().toInstant().isAfter(now)) {
            throw new IllegalArgumentException("Calories can be recorded after the scheduled start");
        }
    }

    public boolean reminderDueAt(Instant now) {
        Instant start = startsAt().toInstant();
        return !now.isBefore(start.minus(REMINDER_LEAD)) && now.isBefore(start);
    }

    public ZonedDateTime startsAt() {
        return time.atZone(ZoneId.of(zone));
    }

    public boolean workout() {
        return activity != Activity.DOCTOR;
    }

    public String displayTitle() {
        return title == null || title.isBlank() ? activity.label : title.strip();
    }
}
