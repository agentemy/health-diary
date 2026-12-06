package com.example.healthdiary.monitoring;

import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.monitoring.domain.PlannedActivity;
import com.example.healthdiary.monitoring.domain.PlannedActivity.Activity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/weekly-plan")
public class WeeklyPlan {
    public record Workout(@NotBlank @Size(max=500) String text) {}
    public record PlanRequest(@NotNull Activity activity, @NotNull LocalDateTime time,
                              @NotBlank @Size(max=80) String zone, @Size(max=80) String title,
                              @Positive @Max(PlannedActivity.MAX_CALORIES) Integer calories) {}

    private final WeeklyPlanService plans;

    WeeklyPlan(WeeklyPlanService plans) {
        this.plans = plans;
    }

    @GetMapping
    public List<Row<PlannedActivity>> list(Principal user, @RequestParam LocalDate from) {
        return plans.list(user.getName(), from);
    }

    @PostMapping
    public void save(Principal user, @RequestParam(required=false) UUID id, @Valid @RequestBody PlanRequest plan) {
        try {
            plans.save(user.getName(), id,
                new PlannedActivity(plan.activity(), plan.time(), plan.zone(), plan.title(), plan.calories()));
        } catch (IllegalArgumentException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage(), error);
        }
    }

    @DeleteMapping("/{id}")
    public void delete(Principal user, @PathVariable UUID id) {
        plans.delete(user.getName(), id);
    }

    @PostMapping("/estimate")
    public Map<String, Integer> estimate(@Valid @RequestBody Workout workout) {
        int calories = plans.estimate(workout.text())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY));
        return Map.of("calories", calories);
    }
}
