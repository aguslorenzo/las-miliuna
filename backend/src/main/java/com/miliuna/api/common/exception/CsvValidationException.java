package com.miliuna.api.common.exception;

import java.util.List;

public class CsvValidationException extends RuntimeException {

    private final List<CsvRowError> rowErrors;

    public CsvValidationException(String message, List<CsvRowError> rowErrors) {
        super(message);
        this.rowErrors = rowErrors != null ? List.copyOf(rowErrors) : List.of();
    }

    public List<CsvRowError> getRowErrors() {
        return rowErrors;
    }
}
