package com.example.healthdiary.history;

import com.example.healthdiary.Records;
import com.example.healthdiary.history.History.Visit;
import com.example.healthdiary.history.History.Entry;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class HistoryQueries {
    final Records<Entry> entries;

    public HistoryQueries(JdbcTemplate db, ObjectMapper json) {
        this.entries = new Records<>(db, json, "history", Entry.class);
    }

    public List<Records.Row<Visit>> list(String owner) {
        return entries.all(owner).stream().map(row -> new Records.Row<>(row.id(), row.data().visit())).toList();
    }

    public List<Records.Row<Visit>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return list(owner).stream().filter(row -> {
            LocalDate date = row.data().date();
            return !date.isBefore(from) && !date.isAfter(to);
        }).toList();
    }
}
