package com.example.healthdiary;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** In-memory collection owned by one feature. All lookups are scoped to the signed-in user. */
public class Records<T> {
    public record Row<T>(UUID id, T data) {}
    private final Map<String, LinkedHashMap<UUID,T>> users = new HashMap<>();

    public synchronized List<Row<T>> all(String user) {
        return users.getOrDefault(user, new LinkedHashMap<>()).entrySet().stream()
            .map(e -> new Row<>(e.getKey(), e.getValue())).toList();
    }
    public synchronized T get(String user, UUID id) {
        T value = users.getOrDefault(user, new LinkedHashMap<>()).get(id);
        if (value == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return value;
    }
    public synchronized UUID save(String user, UUID id, T value) {
        if (id == null) id = UUID.randomUUID();
        else get(user, id);
        users.computeIfAbsent(user, key -> new LinkedHashMap<>()).put(id, value);
        return id;
    }
    public synchronized void remove(String user, UUID id) {
        get(user, id);
        users.get(user).remove(id);
    }
}
