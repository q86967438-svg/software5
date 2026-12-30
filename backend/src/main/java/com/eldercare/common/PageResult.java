package com.eldercare.common;

import java.util.List;

public record PageResult<T>(List<T> items, long total, int page, int size) {
    /** Slice an already filtered and sorted list using a one-based page. */
    public static <T> List<T> slice(List<T> rows, int page, int size) {
        if (page < 1 || size < 1) {
            throw new IllegalArgumentException("page and size must be positive");
        }
        long start = (page - 1L) * size;
        if (start >= rows.size()) {
            return List.of();
        }
        return rows.subList((int) start, (int) Math.min(start + size, rows.size()));
    }

    public List<T> getRecords() {
        return items;
    }
}
