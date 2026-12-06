package com.example.healthdiary.nutrition;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.nutrition.api.Meals.Portion;
import com.example.healthdiary.nutrition.api.Meals.Meal;
import java.security.Principal;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/meals")
public class Nutrition {
    private final NutritionQueries queries;
    private final Records<Meal> meals;

    public Nutrition(NutritionQueries queries) {
        this.queries = queries;
        this.meals = queries.meals;
    }
    @GetMapping public List<Row<Meal>> list(Principal p){return queries.list(p.getName());}
    @PostMapping public void save(Principal p,@RequestParam(required=false) UUID id,@Valid @RequestBody Portion portion){
        meals.save(p.getName(),id,new Meal(portion,portion.totals()));
    }
    @DeleteMapping("/{id}") public void delete(Principal p,@PathVariable UUID id){meals.remove(p.getName(),id);}
}
