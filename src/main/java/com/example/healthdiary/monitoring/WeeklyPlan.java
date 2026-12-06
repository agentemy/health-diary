package com.example.healthdiary.monitoring;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.notifications.api.ReminderDue;
import com.example.healthdiary.ai.api.TextGenerator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/weekly-plan")
public class WeeklyPlan {
    public enum Activity {
        DOCTOR("Приём у врача"), RUNNING("Бег"), GYM("Занятие в спортзале"),
        SWIMMING("Плавание"), OTHER("Тренировка");

        private final String label;

        Activity(String label) {
            this.label = label;
        }
    }

    public record Plan(@NotNull Activity activity, @NotNull LocalDateTime time,
                       @NotBlank @Size(max=80) String zone, @Size(max=80) String title,
                       @Positive @Max(20000) Integer calories) {}
    public record Workout(@NotBlank @Size(max=500) String text) {}

    private final Records<Plan> plans;
    private final ApplicationEventPublisher events;
    private final TextGenerator generator;

    public WeeklyPlan(JdbcTemplate db, ObjectMapper json, ApplicationEventPublisher events, TextGenerator generator) {
        this.plans = new Records<>(db, json, "weekly-plan", Plan.class);
        this.events = events;
        this.generator = generator;
    }

    @GetMapping
    public List<Row<Plan>> list(Principal user, @RequestParam LocalDate from) {
        LocalDate until = from.plusDays(7);
        return plans.all(user.getName()).stream().filter(row -> {
            LocalDate date = row.data().time().toLocalDate();
            return !date.isBefore(from) && date.isBefore(until);
        }).toList();
    }

    @PostMapping
    public void save(Principal user, @RequestParam(required=false) UUID id, @Valid @RequestBody Plan plan) {
        ZonedDateTime time = zonedTime(plan);
        if (plan.calories() != null && (plan.activity() == Activity.DOCTOR || time.isAfter(ZonedDateTime.now()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        plans.save(user.getName(), id, plan);
    }

    @DeleteMapping("/{id}")
    public void delete(Principal user, @PathVariable UUID id) {
        plans.remove(user.getName(), id);
    }

    @PostMapping("/estimate")
    public Map<String, Integer> estimate(@Valid @RequestBody Workout workout) {
        String reply = generator.generate(
            "Приблизительно оцени затраченные килокалории для описанной физической активности. "
            + "Если данных о массе тела нет, ориентируйся на условного взрослого массой 70 кг. "
            + "Верни только целое число от 1 до 20000, либо 0, если оценить невозможно.", workout.text()).strip();
        if (!reply.matches("[1-9][0-9]{0,4}") || Integer.parseInt(reply) > 20000) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return Map.of("calories", Integer.parseInt(reply));
    }

    @Scheduled(fixedDelay=30000)
    public synchronized void remind() {
        Instant now = Instant.now();
        for (String owner : plans.owners()) {
            for (var row : plans.all(owner)) {
                Plan plan = row.data();
                ZonedDateTime time = zonedTime(plan);
                Instant start = time.toInstant();
                if (now.isBefore(start.minusSeconds(7200)) || !now.isBefore(start)) continue;
                String title = plan.title() == null || plan.title().isBlank() ? plan.activity().label : plan.title().strip();
                String message = title + " в " + plan.time().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
                if (plan.activity() != Activity.DOCTOR) message += ". Измерьте пульс до тренировки и после.";
                events.publishEvent(new ReminderDue(owner, row.id(), plan.time().toLocalDate(),
                    message, LocalDateTime.ofInstant(now, time.getZone()), true));
            }
        }
    }

    private static ZonedDateTime zonedTime(Plan plan) {
        try {
            return plan.time().atZone(ZoneId.of(plan.zone()));
        } catch (DateTimeException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid time zone");
        }
    }
}
