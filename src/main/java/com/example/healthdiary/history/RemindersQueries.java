package com.example.healthdiary.history;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.history.api.MedicationSchedules;
import com.example.healthdiary.history.api.MedicationSchedules.Schedule;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class RemindersQueries implements MedicationSchedules {
    final Records<Schedule> schedules;

    public RemindersQueries(JdbcTemplate db) {
        this.schedules = new Records<>(db, "diary_medication_schedule",
            "medicine, take_at, start_date, end_date, zone_id",
            (row, index) -> new Schedule(row.getString("medicine"), row.getObject("take_at", LocalTime.class),
                row.getObject("start_date", LocalDate.class), row.getObject("end_date", LocalDate.class),
                row.getString("zone_id")),
            schedule -> new Object[]{schedule.medicine(), schedule.time(), schedule.start(), schedule.end(), schedule.zone()});
    }

    public List<Row<Schedule>> list(String owner) {
        return schedules.all(owner);
    }

    @Override
    public List<Row<Schedule>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return schedules.forOwner(owner, "start_date <= ? AND end_date >= ?", to, from);
    }
}
