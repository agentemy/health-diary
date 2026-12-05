package com.example.healthdiary.monitoring;

import com.example.healthdiary.Records;
import com.example.healthdiary.monitoring.Monitoring.Measurement;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class MonitoringQueries {
    final Records<Measurement> readings;

    public MonitoringQueries(JdbcTemplate db, ObjectMapper json) {
        this.readings = new Records<>(db, json, "monitoring", Measurement.class);
    }

    public List<Records.Row<Measurement>> list(String owner) {
        return readings.all(owner);
    }

    public List<Records.Row<Measurement>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return list(owner).stream().filter(row -> {
            LocalDate date = row.data().time().toLocalDate();
            return !date.isBefore(from) && !date.isAfter(to);
        }).toList();
    }
}
