package com.example.healthdiary.monitoring;

import com.example.healthdiary.Records;
import com.example.healthdiary.monitoring.domain.PlannedActivity;
import com.example.healthdiary.monitoring.domain.PlannedActivity.Activity;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.notifications.api.ReminderDue;
import com.example.healthdiary.ai.api.TextGenerator;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.OptionalInt;
import org.springframework.stereotype.Service;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

@Service
class WeeklyPlanService {
    private static final DateTimeFormatter CLOCK_TIME = DateTimeFormatter.ofPattern("HH:mm");
    private final Records<PlannedActivity> plans;
    private final ApplicationEventPublisher events;
    private final TextGenerator generator;

    WeeklyPlanService(JdbcTemplate db, ApplicationEventPublisher events, TextGenerator generator) {
        this.plans = new Records<>(db, "diary_planned_activity", "activity, starts_at, zone_id, title, calories",
            (row, index) -> new PlannedActivity(Activity.valueOf(row.getString("activity")),
                row.getObject("starts_at", LocalDateTime.class), row.getString("zone_id"),
                row.getString("title"), row.getObject("calories", Integer.class)),
            plan -> new Object[]{plan.activity().name(), plan.time(), plan.zone(), plan.title(), plan.calories()});
        this.events = events;
        this.generator = generator;
    }

    List<Row<PlannedActivity>> list(String owner, LocalDate from) {
        return plans.forOwner(owner, "starts_at >= ? AND starts_at < ?", from.atStartOfDay(),
            from.plusDays(7).atStartOfDay());
    }

    void save(String owner, UUID id, PlannedActivity plan) {
        plan.validateAt(Instant.now());
        plans.save(owner, id, plan);
    }

    void delete(String owner, UUID id) {
        plans.remove(owner, id);
    }

    OptionalInt estimate(String text) {
        String reply = generator.generate(
            "Приблизительно оцени затраченные килокалории для описанной физической активности. "
            + "Если данных о массе тела нет, ориентируйся на условного взрослого массой 70 кг. "
            + "Верни только целое число от 1 до 20000, либо 0, если оценить невозможно.", text).strip();
        if (!reply.matches("[1-9][0-9]{0,4}") || Integer.parseInt(reply) > PlannedActivity.MAX_CALORIES) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(Integer.parseInt(reply));
    }

    synchronized void remind() {
        Instant now = Instant.now();
        LocalDateTime utc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        // Bound the SQL scan, then apply the exact window in each activity's time zone.
        for (var row : plans.scheduledCandidates("starts_at >= ? AND starts_at < ?",
                utc.minusDays(2), utc.plusDays(2))) {
            PlannedActivity plan = row.data();
            if (!plan.reminderDueAt(now)) continue;
            String message = plan.displayTitle() + " в " + plan.time().format(CLOCK_TIME);
            if (plan.workout()) message += ". Измерьте пульс до тренировки и после.";
            events.publishEvent(new ReminderDue(row.owner(), row.id(), plan.time().toLocalDate(),
                message, LocalDateTime.ofInstant(now, plan.startsAt().getZone()), ReminderDue.Source.PLANNED_ACTIVITY));
        }
    }
}
