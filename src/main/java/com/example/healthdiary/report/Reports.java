package com.example.healthdiary.report;

import java.security.Principal;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public record Reports(ReportService reports) {
    @GetMapping("/api/report")
    public Map<String, Object> build(Principal user, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        if (from.isAfter(to)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return reports.build(user.getName(), from, to);
    }
}
