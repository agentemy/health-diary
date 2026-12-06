package com.example.healthdiary.nutrition.api;

import com.example.healthdiary.shared.api.Row;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.validation.constraints.*;
import java.util.List;

public interface Meals {
    enum MealType { BREAKFAST, LUNCH, SNACK, DINNER }

    record Portion(@NotNull LocalDateTime time,@NotBlank @Size(max=150) String food,
        @Positive double grams,@PositiveOrZero double kcal,@PositiveOrZero double protein,
        @PositiveOrZero double fat,@PositiveOrZero double carbs, @Size(max=40) String source, MealType mealType) {
        public double[] totals(){return new double[]{grams*kcal/100,grams*protein/100,grams*fat/100,grams*carbs/100};}
    }
    record Meal(Portion portion,double[] totals){}

    List<Row<Meal>> forPeriod(String owner, LocalDate from, LocalDate to);
}
