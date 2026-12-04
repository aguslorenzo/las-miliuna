package com.miliuna.api.common.exception;

public record CsvRowError(
        int row,
        String column,
        String value,
        String message
) {
}
