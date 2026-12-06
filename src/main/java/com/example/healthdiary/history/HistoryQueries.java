package com.example.healthdiary.history;

import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.history.api.Visits;
import com.example.healthdiary.history.api.Visits.Visit;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class HistoryQueries implements Visits {
    private static final String VISITS = """
        SELECT v.id, v.visit_date, v.doctor, v.note, a.visit_id IS NOT NULL AS attached
        FROM diary_visit v
        LEFT JOIN diary_visit_attachment a ON (a.owner, a.visit_id) = (v.owner, v.id)
        WHERE v.owner = ?
        """;
    private final JdbcTemplate db;

    public HistoryQueries(JdbcTemplate db) {
        this.db = db;
    }

    public List<Row<Visit>> list(String owner) {
        return queryVisits("", owner);
    }

    @Override
    public List<Row<Visit>> forPeriod(String owner, LocalDate from, LocalDate to) {
        return queryVisits("AND v.visit_date BETWEEN ? AND ? ", owner, from, to);
    }

    private List<Row<Visit>> queryVisits(String period, Object... args) {
        return db.query(VISITS + period + "ORDER BY v.position", (row, index) ->
            new Row<>(row.getObject("id", UUID.class), new Visit(row.getObject("visit_date", LocalDate.class),
                row.getString("doctor"), row.getString("note"), row.getBoolean("attached"))), args);
    }

    @Transactional
    public void save(String owner, UUID id, LocalDate date, String doctor, String note, byte[] pdf) {
        UUID visitId = id == null ? UUID.randomUUID() : id;
        if (id == null) {
            db.update("INSERT INTO diary_visit (owner, id, visit_date, doctor, note) VALUES (?, ?, ?, ?, ?)",
                owner, visitId, date, doctor, note);
        } else {
            requireVisit(db.update("UPDATE diary_visit SET visit_date = ?, doctor = ?, note = ? WHERE owner = ? AND id = ?",
                date, doctor, note, owner, visitId));
        }
        if (pdf != null) {
            db.update("""
                INSERT INTO diary_visit_attachment (owner, visit_id, pdf) VALUES (?, ?, ?)
                ON CONFLICT (owner, visit_id) DO UPDATE SET pdf = EXCLUDED.pdf
                """, owner, visitId, pdf);
        }
    }

    byte[] attachment(String owner, UUID id) {
        return db.query("SELECT pdf FROM diary_visit_attachment WHERE owner = ? AND visit_id = ?",
            (row, index) -> row.getBytes("pdf"), owner, id).stream().findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    void remove(String owner, UUID id) {
        requireVisit(db.update("DELETE FROM diary_visit WHERE owner = ? AND id = ?", owner, id));
    }

    private static void requireVisit(int affected) {
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
