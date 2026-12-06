package com.example.healthdiary.shared.api;

import java.util.UUID;

public record Row<T>(UUID id, T data) {}
