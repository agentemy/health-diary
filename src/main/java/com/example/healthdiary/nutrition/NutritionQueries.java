package com.example.healthdiary.nutrition;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.nutrition.api.Meals;
import com.example.healthdiary.nutrition.api.Meals.Meal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
class NutritionQueries implements Meals {
    final Records<Meal> meals;

    public NutritionQueries(JdbcTemplate db, ObjectMapper json) {
        this.meals = new Records<>(db, json, "nutrition", Meal.class);
    }

    public List<Row<Meal>> list(String owner) {
        return meals.all(owner);
    }

    @Override
    public List<Row<Meal>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return list(owner).stream().filter(row -> {
            LocalDate date = row.data().portion().time().toLocalDate();
            return !date.isBefore(from) && !date.isAfter(to);
        }).toList();
    }
}
