package com.example.healthdiary.nutrition;

import com.example.healthdiary.integrations.TextGenerator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/nutrition-goals/{date}")
public class NutritionGoals {
    public record Goal(@NotNull @Positive @Digits(integer=5, fraction=2) BigDecimal kcal,
                       @NotNull @PositiveOrZero @Digits(integer=5, fraction=2) BigDecimal protein,
                       @NotNull @PositiveOrZero @Digits(integer=5, fraction=2) BigDecimal fat,
                       @NotNull @PositiveOrZero @Digits(integer=5, fraction=2) BigDecimal carbs) {}
    public record DailyGoal(Goal goal) {}

    private final JdbcTemplate db;
    private final NutritionQueries meals;
    private final TextGenerator generator;

    public NutritionGoals(JdbcTemplate db, NutritionQueries meals, TextGenerator generator) {
        this.db = db;
        this.meals = meals;
        this.generator = generator;
    }

    @GetMapping
    public DailyGoal get(Principal user, @PathVariable LocalDate date) {
        return new DailyGoal(findGoal(user.getName(), date));
    }

    @PutMapping
    public DailyGoal save(Principal user, @PathVariable LocalDate date, @Valid @RequestBody Goal goal) {
        db.update("""
            INSERT INTO diary_nutrition_goal (owner, goal_date, kcal, protein, fat, carbs)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (owner, goal_date) DO UPDATE SET
                kcal = EXCLUDED.kcal, protein = EXCLUDED.protein,
                fat = EXCLUDED.fat, carbs = EXCLUDED.carbs
            """, user.getName(), date, goal.kcal(), goal.protein(), goal.fat(), goal.carbs());
        return new DailyGoal(goal);
    }

    @PostMapping("/advice")
    public Map<String, String> advice(Principal user, @PathVariable LocalDate date) {
        String owner = user.getName();
        Goal goal = findGoal(owner, date);
        if (goal == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        double[] totals = new double[4];
        for (var row : meals.forPeriod(owner, date, date)) {
            double[] values = row.data().totals();
            for (int i = 0; i < totals.length; i++) totals[i] += values[i];
        }
        String input = "Цели КБЖУ: " + goal + "\nЗаписано: " + Arrays.toString(totals);
        return Map.of("text", generator.generate(
            "На русском сравни записанные значения КБЖУ (ккал, белки, жиры, углеводы) с целями пользователя. "
            + "Укажи остаток или превышение и предложи 1–2 общих идеи планирования оставшихся приёмов пищи. "
            + "Не оценивай пригодность заданных целей, не назначай диеты и не советуй компенсировать превышение ограничениями.",
            input));
    }

    private Goal findGoal(String owner, LocalDate date) {
        return db.query("""
            SELECT kcal, protein, fat, carbs FROM diary_nutrition_goal WHERE owner = ? AND goal_date = ?
            """, (row, index) -> new Goal(row.getBigDecimal(1), row.getBigDecimal(2),
                row.getBigDecimal(3), row.getBigDecimal(4)), owner, date).stream().findFirst().orElse(null);
    }
}
