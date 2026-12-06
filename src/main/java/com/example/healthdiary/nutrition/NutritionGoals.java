package com.example.healthdiary.nutrition;

import com.example.healthdiary.nutrition.NutritionGoalService.Goal;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/nutrition-goals/{date}")
public class NutritionGoals {
    public record DailyGoal(Goal goal) {}

    private final NutritionGoalService goals;

    NutritionGoals(NutritionGoalService goals) {
        this.goals = goals;
    }

    @GetMapping
    public DailyGoal get(Principal user, @PathVariable LocalDate date) {
        return new DailyGoal(goals.findGoal(user.getName(), date));
    }

    @PutMapping
    public DailyGoal save(Principal user, @PathVariable LocalDate date, @Valid @RequestBody Goal goal) {
        goals.save(user.getName(), date, goal);
        return new DailyGoal(goal);
    }

    @PostMapping("/advice")
    public Map<String, String> advice(Principal user, @PathVariable LocalDate date) {
        String text = goals.advice(user.getName(), date)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return Map.of("text", text);
    }
}
