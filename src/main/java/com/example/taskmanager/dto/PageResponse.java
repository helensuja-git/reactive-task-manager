package com.example.taskmanager.dto;

import java.util.List;
import java.util.function.Function;

public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static <T> PageResponse<T> of(List<T> allItems, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        long total = allItems.size();
        int totalPages = (int) Math.ceil((double) total / safeSize);

        List<T> slice = allItems.stream()
                .skip((long) safePage * safeSize)
                .limit(safeSize)
                .toList();

        return new PageResponse<>(slice, safePage, safeSize, total, totalPages);
    }

    public <R> PageResponse<R> map(Function<? super T, ? extends R> mapper) {
        List<R> mapped = items.stream().<R>map(mapper).toList();
        return new PageResponse<>(mapped, page, size, totalElements, totalPages);
    }
}