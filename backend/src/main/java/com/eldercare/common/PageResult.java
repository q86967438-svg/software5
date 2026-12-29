package com.eldercare.common;

import java.util.List;

public record PageResult<T>(List<T> items, long total, int page, int size) {
    public List<T> getRecords() {
        return items;
    }
}