package com.example.healthdiary;

import com.example.healthdiary.shared.api.Row;
import java.util.*;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

/** Owner-scoped operations for typed diary tables. SQL identifiers come from application code. */
public class Records<T> {
    public record OwnedRow<T>(String owner, UUID id, T data) {}

    private final JdbcTemplate db;
    private final String table;
    private final String selectedColumns;
    private final RowMapper<T> mapper;
    private final Function<T, Object[]> values;
    private final String insertSql;
    private final String updateSql;

    public Records(JdbcTemplate db, String table, String columns, RowMapper<T> mapper, Function<T, Object[]> values) {
        this.db = db;
        this.table = table;
        this.selectedColumns = columns;
        this.mapper = mapper;
        this.values = values;
        var names = columns.split(", ");
        String placeholders = String.join(", ", Collections.nCopies(names.length, "?"));
        String assignments = String.join(", ", Arrays.stream(names).map(name -> name + " = ?").toList());
        this.insertSql = "INSERT INTO " + table + " (" + columns + ", owner, id) VALUES (" + placeholders + ", ?, ?)";
        this.updateSql = "UPDATE " + table + " SET " + assignments + " WHERE owner = ? AND id = ?";
    }

    public List<Row<T>> all(String user) {
        return forOwner(user, "TRUE");
    }

    public List<Row<T>> forOwner(String user, String predicate, Object... args) {
        Object[] parameters = new Object[args.length + 1];
        parameters[0] = user;
        System.arraycopy(args, 0, parameters, 1, args.length);
        return db.query("SELECT id, " + selectedColumns + " FROM " + table
                + " WHERE owner = ? AND (" + predicate + ") ORDER BY position",
            (row, index) -> new Row<>(row.getObject("id", UUID.class), mapper.mapRow(row, index)), parameters);
    }

    public List<OwnedRow<T>> scheduledCandidates(String predicate, Object... args) {
        return db.query("SELECT owner, id, " + selectedColumns + " FROM " + table
                + " WHERE " + predicate + " ORDER BY owner, position",
            (row, index) -> new OwnedRow<>(row.getString("owner"), row.getObject("id", UUID.class),
                mapper.mapRow(row, index)), args);
    }

    public UUID save(String user, UUID id, T value) {
        UUID recordId = id == null ? UUID.randomUUID() : id;
        Object[] fields = values.apply(value);
        Object[] parameters = Arrays.copyOf(fields, fields.length + 2);
        parameters[fields.length] = user;
        parameters[fields.length + 1] = recordId;
        requireRecord(db.update(id == null ? insertSql : updateSql, parameters));
        return recordId;
    }

    public void remove(String user, UUID id) {
        requireRecord(db.update("DELETE FROM " + table + " WHERE owner = ? AND id = ?", user, id));
    }

    private static void requireRecord(int affected) {
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
