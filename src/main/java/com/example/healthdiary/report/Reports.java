package com.example.healthdiary.report;

import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import com.example.healthdiary.history.History;
import com.example.healthdiary.monitoring.Monitoring;
import com.example.healthdiary.nutrition.Nutrition;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
public record Reports(History history, Monitoring monitoring, Nutrition nutrition, com.example.healthdiary.history.Reminders reminders) {
    @GetMapping("/api/report") public Map<String,Object> build(Principal user,@RequestParam LocalDate from,@RequestParam LocalDate to) {
        if (from.isAfter(to)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        java.util.function.Predicate<LocalDate> inside = date -> !date.isBefore(from) && !date.isAfter(to);
        return Map.of("visits",history.list(user).stream().filter(r->inside.test(r.data().date())).toList(),
            "measurements",monitoring.list(user).stream().filter(r->inside.test(r.data().time().toLocalDate())).toList(),
            "meals",nutrition.list(user).stream().filter(r->inside.test(r.data().portion().time().toLocalDate())).toList(),
            "medicines",reminders.list(user).stream().filter(r->!r.data().start().isAfter(to) && !r.data().end().isBefore(from)).toList());
    }
}
