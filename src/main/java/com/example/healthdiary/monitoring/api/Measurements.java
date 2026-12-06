package com.example.healthdiary.monitoring.api;

import com.example.healthdiary.shared.api.Row;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.validation.constraints.*;
import java.util.List;

public interface Measurements {
    enum Metric { PULSE, SYS, DIA, GLUCOSE }
    record Measurement(@NotNull LocalDateTime time, @NotNull Metric metric,
        @Positive @NotNull Double value, @PositiveOrZero Double low, @PositiveOrZero Double high,
        @Size(max=100) String context) {
        public boolean outside() {return (low != null && value < low) || (high != null && value > high);}
    }

    List<Row<Measurement>> forPeriod(String owner, LocalDate from, LocalDate to);
}
