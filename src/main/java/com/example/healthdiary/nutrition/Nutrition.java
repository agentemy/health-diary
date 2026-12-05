package com.example.healthdiary.nutrition;

import com.example.healthdiary.Records;
import java.security.Principal;
import java.time.LocalDateTime;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/meals")
public class Nutrition {
    public enum MealType { BREAKFAST, LUNCH, SNACK, DINNER }

    public record Portion(@NotNull LocalDateTime time,@NotBlank @Size(max=150) String food,
        @Positive double grams,@PositiveOrZero double kcal,@PositiveOrZero double protein,
        @PositiveOrZero double fat,@PositiveOrZero double carbs, @Size(max=40) String source, MealType mealType) {
        public double[] totals(){return new double[]{grams*kcal/100,grams*protein/100,grams*fat/100,grams*carbs/100};}
    }
    public record Meal(Portion portion,double[] totals){}
    private final NutritionQueries queries;
    private final Records<Meal> meals;

    public Nutrition(NutritionQueries queries) {
        this.queries = queries;
        this.meals = queries.meals;
    }
    @GetMapping public List<Records.Row<Meal>> list(Principal p){return queries.list(p.getName());}
    @PostMapping public void save(Principal p,@RequestParam(required=false) UUID id,@Valid @RequestBody Portion portion){
        meals.save(p.getName(),id,new Meal(portion,portion.totals()));
    }
    @DeleteMapping("/{id}") public void delete(Principal p,@PathVariable UUID id){meals.remove(p.getName(),id);}
}
