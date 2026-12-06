package com.example.healthdiary.nutrition;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.nutrition.api.Meals;
import com.example.healthdiary.nutrition.api.Meals.Meal;
import com.example.healthdiary.nutrition.api.Meals.MealType;
import com.example.healthdiary.nutrition.api.Meals.Portion;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class NutritionQueries implements Meals {
    final Records<Meal> meals;

    public NutritionQueries(JdbcTemplate db) {
        this.meals = new Records<>(db, "diary_meal",
            "eaten_at, food, grams, kcal_per_100g, protein_per_100g, fat_per_100g, carbs_per_100g, source, meal_type",
            (row, index) -> {
                String type = row.getString("meal_type");
                var portion = new Portion(row.getObject("eaten_at", LocalDateTime.class), row.getString("food"),
                    row.getDouble("grams"), row.getDouble("kcal_per_100g"), row.getDouble("protein_per_100g"),
                    row.getDouble("fat_per_100g"), row.getDouble("carbs_per_100g"), row.getString("source"),
                    type == null ? null : MealType.valueOf(type));
                return new Meal(portion, portion.totals());
            }, meal -> {
                Portion portion = meal.portion();
                return new Object[]{portion.time(), portion.food(), portion.grams(), portion.kcal(), portion.protein(),
                    portion.fat(), portion.carbs(), portion.source(),
                    portion.mealType() == null ? null : portion.mealType().name()};
            });
    }

    public List<Row<Meal>> list(String owner) {
        return meals.all(owner);
    }

    @Override
    public List<Row<Meal>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return meals.forOwner(owner, "eaten_at >= ? AND eaten_at < ?", from.atStartOfDay(), to.plusDays(1).atStartOfDay());
    }
}
