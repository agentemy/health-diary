package com.example.healthdiary.monitoring.domain;

import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static com.example.healthdiary.monitoring.domain.PlannedActivity.Activity.DOCTOR;
import static com.example.healthdiary.monitoring.domain.PlannedActivity.Activity.RUNNING;
import static org.junit.jupiter.api.Assertions.*;

class PlannedActivityTest {
    private static final LocalDateTime NOON = LocalDateTime.parse("2026-12-06T12:00");
    private static final Instant START = Instant.parse("2026-12-06T09:00:00Z");

    @Test
    void reminderWindowIncludesTwoHoursBeforeStartAndExcludesStart() {
        var plan = new PlannedActivity(RUNNING, NOON, "Europe/Moscow", null, null);
        Instant reminder = Instant.parse("2026-12-06T07:00:00Z");

        assertFalse(plan.reminderDueAt(reminder.minusSeconds(1)));
        assertTrue(plan.reminderDueAt(reminder));
        assertTrue(plan.reminderDueAt(START.minusSeconds(1)));
        assertFalse(plan.reminderDueAt(START));
    }

    @Test
    void reminderUsesElapsedTimeAcrossDaylightSavingChange() {
        var plan = new PlannedActivity(RUNNING, LocalDateTime.parse("2026-03-08T04:00"),
            "America/New_York", null, null);

        assertFalse(plan.reminderDueAt(Instant.parse("2026-03-08T05:59:59Z")));
        assertTrue(plan.reminderDueAt(Instant.parse("2026-03-08T06:00:00Z")));
        assertEquals(Instant.parse("2026-03-08T08:00:00Z"), plan.startsAt().toInstant());
    }

    @Test
    void workoutCaloriesCanBeRecordedFromTheScheduledStart() {
        var workout = new PlannedActivity(RUNNING, NOON, "Europe/Moscow", null, 250);
        var withoutCalories = new PlannedActivity(RUNNING, NOON, "Europe/Moscow", null, null);

        assertThrows(IllegalArgumentException.class, () -> workout.validateAt(START.minusSeconds(1)));
        assertDoesNotThrow(() -> workout.validateAt(START));
        assertDoesNotThrow(() -> withoutCalories.validateAt(START.minusSeconds(1)));
    }

    @Test
    void doctorAppointmentCannotRecordWorkoutCalories() {
        assertThrows(IllegalArgumentException.class,
            () -> new PlannedActivity(DOCTOR, NOON, "Europe/Moscow", null, 250));
        assertFalse(new PlannedActivity(DOCTOR, NOON, "Europe/Moscow", null, null).workout());
    }

    @Test
    void readsAndWritesExistingPlanShape() {
        var json = new ObjectMapper();
        var oldPayload = json.readTree("""
            {"activity":"RUNNING","time":"2026-12-06T12:00:00","zone":"Europe/Moscow",
             "title":"Evening run","calories":null}
            """);
        var plan = json.treeToValue(oldPayload, PlannedActivity.class);

        assertEquals(NOON, plan.time());
        assertEquals("Evening run", plan.displayTitle());
        assertEquals(oldPayload, json.valueToTree(plan));
    }

}
