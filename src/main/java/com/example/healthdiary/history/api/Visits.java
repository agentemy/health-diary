package com.example.healthdiary.history.api;

import com.example.healthdiary.shared.api.Row;
import java.time.LocalDate;
import java.util.List;

public interface Visits {
    record Visit(LocalDate date, String doctor, String note, boolean attached) {}

    List<Row<Visit>> forPeriod(String owner, LocalDate from, LocalDate to);
}
