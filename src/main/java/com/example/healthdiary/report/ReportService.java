package com.example.healthdiary.report;

import com.example.healthdiary.history.HistoryQueries;
import com.example.healthdiary.history.RemindersQueries;
import com.example.healthdiary.monitoring.MonitoringQueries;
import com.example.healthdiary.nutrition.NutritionQueries;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public record ReportService(HistoryQueries history, MonitoringQueries monitoring,
                            NutritionQueries nutrition, RemindersQueries reminders) {
    public Map<String, Object> build(String owner, LocalDate from, LocalDate to) {
        return Map.of(
            "visits", history.forPeriod(owner, from, to),
            "measurements", monitoring.forPeriod(owner, from, to),
            "meals", nutrition.forPeriod(owner, from, to),
            "medicines", reminders.forPeriod(owner, from, to));
    }
}
