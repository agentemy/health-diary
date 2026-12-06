package com.example.healthdiary.nutrition;

import com.example.healthdiary.ai.api.TextGenerator;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;

@Service
class NutritionGoalService {
    public record Goal(@NotNull @Positive @Digits(integer=5, fraction=2) BigDecimal kcal,
                       @NotNull @PositiveOrZero @Digits(integer=5, fraction=2) BigDecimal protein,
                       @NotNull @PositiveOrZero @Digits(integer=5, fraction=2) BigDecimal fat,
                       @NotNull @PositiveOrZero @Digits(integer=5, fraction=2) BigDecimal carbs) {}

    private final JdbcTemplate db;
    private final NutritionQueries meals;
    private final TextGenerator generator;

    NutritionGoalService(JdbcTemplate db, NutritionQueries meals, TextGenerator generator) {
        this.db = db;
        this.meals = meals;
        this.generator = generator;
    }

    void save(String owner, LocalDate date, Goal goal) {
        db.update("""
            INSERT INTO diary_nutrition_goal (owner, goal_date, kcal, protein, fat, carbs)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (owner, goal_date) DO UPDATE SET
                kcal = EXCLUDED.kcal, protein = EXCLUDED.protein,
                fat = EXCLUDED.fat, carbs = EXCLUDED.carbs
            """, owner, date, goal.kcal(), goal.protein(), goal.fat(), goal.carbs());
    }

    Optional<String> advice(String owner, LocalDate date) {
        Goal goal = findGoal(owner, date);
        if (goal == null) return Optional.empty();
        double[] totals = new double[4];
        for (var row : meals.forPeriod(owner, date, date)) {
            double[] values = row.data().totals();
            for (int i = 0; i < totals.length; i++) totals[i] += values[i];
        }
        String input = "Цели КБЖУ: " + goal + "\nЗаписано: " + Arrays.toString(totals);
        return Optional.of(generator.generate(
            "На русском сравни записанные значения КБЖУ (ккал, белки, жиры, углеводы) с целями пользователя. "
            + "Укажи остаток или превышение и предложи 1–2 общих идеи планирования оставшихся приёмов пищи. "
            + "Не оценивай пригодность заданных целей, не назначай диеты и не советуй компенсировать превышение ограничениями.",
            input));
    }

    Goal findGoal(String owner, LocalDate date) {
        return db.query("""
            SELECT kcal, protein, fat, carbs FROM diary_nutrition_goal WHERE owner = ? AND goal_date = ?
            """, (row, index) -> new Goal(row.getBigDecimal(1), row.getBigDecimal(2),
                row.getBigDecimal(3), row.getBigDecimal(4)), owner, date).stream().findFirst().orElse(null);
    }
}
