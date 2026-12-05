package com.example.healthdiary.history;

import com.example.healthdiary.Records;
import com.example.healthdiary.history.Reminders.Schedule;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class RemindersQueries {
    final Records<Schedule> schedules;

    public RemindersQueries(JdbcTemplate db, ObjectMapper json) {
        this.schedules = new Records<>(db, json, "reminders", Schedule.class);
    }

    public List<Records.Row<Schedule>> list(String owner) {
        return schedules.all(owner);
    }

    public List<Records.Row<Schedule>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return list(owner).stream().filter(row -> {
            return !row.data().start().isAfter(to) && !row.data().end().isBefore(from);
        }).toList();
    }
}
