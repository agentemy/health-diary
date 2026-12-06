package com.example.healthdiary;

import com.example.healthdiary.shared.api.Row;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

/** A PostgreSQL collection owned by one feature. */
public class Records<T> {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final String collection;
    private final Class<T> type;

    public Records(JdbcTemplate db, ObjectMapper json, String collection, Class<T> type) {
        this.db = db;
        this.json = json;
        this.collection = collection;
        this.type = type;
    }

    public List<Row<T>> all(String user) {
        return db.query("""
            SELECT id, payload FROM diary_record WHERE owner = ? AND collection = ? ORDER BY position
            """, (row, index) -> new Row<>(row.getObject(1, UUID.class), json.readValue(row.getString(2), type)),
            user, collection);
    }

    public List<String> owners() {
        return db.queryForList("SELECT DISTINCT owner FROM diary_record WHERE collection = ?", String.class, collection);
    }

    public T get(String user, UUID id) {
        return db.query("""
            SELECT payload FROM diary_record WHERE owner = ? AND collection = ? AND id = ?
            """, (row, index) -> json.readValue(row.getString(1), type), user, collection, id)
            .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public UUID save(String user, UUID id, T value) {
        String payload = json.writeValueAsString(value);
        if (id == null) {
            id = UUID.randomUUID();
            db.update("INSERT INTO diary_record (owner, collection, id, payload) VALUES (?, ?, ?, ?)",
                user, collection, id, payload);
        } else {
            requireRecord(db.update("UPDATE diary_record SET payload = ? WHERE owner = ? AND collection = ? AND id = ?",
                payload, user, collection, id));
        }
        return id;
    }

    public void remove(String user, UUID id) {
        requireRecord(db.update("DELETE FROM diary_record WHERE owner = ? AND collection = ? AND id = ?",
            user, collection, id));
    }

    private static void requireRecord(int affected) {
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
