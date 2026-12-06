package com.example.healthdiary.history;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.history.api.Visits;
import com.example.healthdiary.history.api.Visits.Visit;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
class HistoryQueries implements Visits {
    record Entry(Visit visit, byte[] pdf) {}

    final Records<Entry> entries;

    public HistoryQueries(JdbcTemplate db, ObjectMapper json) {
        this.entries = new Records<>(db, json, "history", Entry.class);
    }

    public List<Row<Visit>> list(String owner) {
        return entries.all(owner).stream().map(row -> new Row<>(row.id(), row.data().visit())).toList();
    }

    @Override
    public List<Row<Visit>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return list(owner).stream().filter(row -> {
            LocalDate date = row.data().date();
            return !date.isBefore(from) && !date.isAfter(to);
        }).toList();
    }
}
