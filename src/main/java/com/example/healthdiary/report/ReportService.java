package com.example.healthdiary.report;

import com.example.healthdiary.history.api.Visits;
import com.example.healthdiary.history.api.MedicationSchedules;
import com.example.healthdiary.monitoring.api.Measurements;
import com.example.healthdiary.nutrition.api.Meals;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public record ReportService(Visits history, Measurements monitoring,
                            Meals nutrition, MedicationSchedules reminders) {
    public Map<String, Object> build(String owner, LocalDate from, LocalDate to) {
        return Map.of(
            "visits", history.forPeriod(owner, from, to),
            "measurements", monitoring.forPeriod(owner, from, to),
            "meals", nutrition.forPeriod(owner, from, to),
            "medicines", reminders.forPeriod(owner, from, to));
    }
}
