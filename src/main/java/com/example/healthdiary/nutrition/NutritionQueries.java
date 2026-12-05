package com.example.healthdiary.nutrition;

import com.example.healthdiary.Records;
import com.example.healthdiary.nutrition.Nutrition.Meal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class NutritionQueries {
    final Records<Meal> meals;

    public NutritionQueries(JdbcTemplate db, ObjectMapper json) {
        this.meals = new Records<>(db, json, "nutrition", Meal.class);
    }

    public List<Records.Row<Meal>> list(String owner) {
        return meals.all(owner);
    }

    public List<Records.Row<Meal>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return list(owner).stream().filter(row -> {
            LocalDate date = row.data().portion().time().toLocalDate();
            return !date.isBefore(from) && !date.isAfter(to);
        }).toList();
    }
}
