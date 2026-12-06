package com.example.healthdiary.monitoring;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.monitoring.api.Measurements.Measurement;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/measurements")
public class Monitoring {
    private final MonitoringQueries queries;
    private final Records<Measurement> readings;

    public Monitoring(MonitoringQueries queries) {
        this.queries = queries;
        this.readings = queries.readings;
    }
    @GetMapping public List<Row<Measurement>> list(Principal p){return queries.list(p.getName());}
    @PostMapping public void save(Principal p,@RequestParam(required=false) UUID id,@RequestBody @Valid Measurement item){
        if (item.low()!=null && item.high()!=null && item.low()>item.high())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        readings.save(p.getName(),id,item);
    }
    @DeleteMapping("/{id}") public void delete(Principal p,@PathVariable UUID id){readings.remove(p.getName(),id);}
}
