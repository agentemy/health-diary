package com.example.healthdiary.monitoring;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.monitoring.api.Measurements;
import com.example.healthdiary.monitoring.api.Measurements.Measurement;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
class MonitoringQueries implements Measurements {
    final Records<Measurement> readings;

    public MonitoringQueries(JdbcTemplate db, ObjectMapper json) {
        this.readings = new Records<>(db, json, "monitoring", Measurement.class);
    }

    public List<Row<Measurement>> list(String owner) {
        return readings.all(owner);
    }

    @Override
    public List<Row<Measurement>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return list(owner).stream().filter(row -> {
            LocalDate date = row.data().time().toLocalDate();
            return !date.isBefore(from) && !date.isAfter(to);
        }).toList();
    }
}
