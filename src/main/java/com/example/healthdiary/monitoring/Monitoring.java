package com.example.healthdiary.monitoring;

import com.example.healthdiary.Records;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/measurements")
public class Monitoring {
    public enum Metric { PULSE, SYS, DIA, GLUCOSE }
    public record Measurement(@NotNull LocalDateTime time, @NotNull Metric metric,
        @Positive @NotNull Double value, @PositiveOrZero Double low, @PositiveOrZero Double high,
        @Size(max=100) String context) {
        public boolean outside() {return (low != null && value < low) || (high != null && value > high);}
    }
    private final Records<Measurement> readings;

    public Monitoring(JdbcTemplate db, ObjectMapper json) {
        readings = new Records<>(db, json, "monitoring", Measurement.class);
    }
    @GetMapping public List<Records.Row<Measurement>> list(Principal p){return readings.all(p.getName());}
    @PostMapping public void save(Principal p,@RequestParam(required=false) UUID id,@RequestBody @Valid Measurement item){
        if (item.low()!=null && item.high()!=null && item.low()>item.high())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        readings.save(p.getName(),id,item);
    }
    @DeleteMapping("/{id}") public void delete(Principal p,@PathVariable UUID id){readings.remove(p.getName(),id);}
}
