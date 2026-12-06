package com.example.healthdiary.history.api;

import com.example.healthdiary.shared.api.Row;
import java.time.LocalDate;
import java.time.LocalTime;
import jakarta.validation.constraints.*;
import java.util.List;

public interface MedicationSchedules {
    record Schedule(@NotBlank @Size(max=150) String medicine,@NotNull LocalTime time,
        @NotNull LocalDate start,@NotNull LocalDate end,@NotBlank String zone){}

    List<Row<Schedule>> forPeriod(String owner, LocalDate from, LocalDate to);
}
