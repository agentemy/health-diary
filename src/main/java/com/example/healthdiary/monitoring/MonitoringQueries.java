package com.example.healthdiary.monitoring;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.monitoring.api.Measurements;
import com.example.healthdiary.monitoring.api.Measurements.Measurement;
import com.example.healthdiary.monitoring.api.Measurements.Metric;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class MonitoringQueries implements Measurements {
    final Records<Measurement> readings;

    public MonitoringQueries(JdbcTemplate db) {
        this.readings = new Records<>(db, "diary_measurement",
            "measured_at, metric, reading, lower_bound, upper_bound, context",
            (row, index) -> new Measurement(row.getObject("measured_at", LocalDateTime.class),
                Metric.valueOf(row.getString("metric")), row.getDouble("reading"),
                (Double) row.getObject("lower_bound"), (Double) row.getObject("upper_bound"), row.getString("context")),
            measurement -> new Object[]{measurement.time(), measurement.metric().name(), measurement.value(),
                measurement.low(), measurement.high(), measurement.context()});
    }

    public List<Row<Measurement>> list(String owner) {
        return readings.all(owner);
    }

    @Override
    public List<Row<Measurement>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return readings.forOwner(owner, "measured_at >= ? AND measured_at < ?",
            from.atStartOfDay(), to.plusDays(1).atStartOfDay());
    }
}
