package com.miliuna.api.catalog.csv;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

public final class ArgentinePriceParser {

    private static final String ERROR_MESSAGE = "El precio unitario debe ser un número válido mayor o igual a 0";
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");

    // Ej: 12.500 o 1.250.000
    private static final Pattern ARGENTINE_THOUSANDS_ONLY = Pattern.compile("^\\d{1,3}(\\.\\d{3})+$");
    // Ej: 12.500,50 o 1.250.000,5
    private static final Pattern ARGENTINE_THOUSANDS_WITH_COMMA_DECIMALS = Pattern.compile("^\\d{1,3}(\\.\\d{3})+,\\d{1,2}$");
    // Ej: 12500,50 o 12500,5
    private static final Pattern COMMA_DECIMALS_ONLY = Pattern.compile("^\\d+,\\d{1,2}$");
    // Ej: 12500.50 o 12500.5
    private static final Pattern DOT_DECIMALS_ONLY = Pattern.compile("^\\d+\\.\\d{1,2}$");
    // Ej: 12500
    private static final Pattern DIGITS_ONLY = Pattern.compile("^\\d+$");

    private ArgentinePriceParser() {
    }

    public static BigDecimal parse(String rawValue) {
        if (rawValue == null) {
            throw new IllegalArgumentException(ERROR_MESSAGE);
        }

        String cleaned = rawValue
                .replace("\u00A0", " ")
                .replace("$", "")
                .replaceAll("(?i)ARS", "")
                .replace(" ", "")
                .trim();

        if (cleaned.isEmpty() || cleaned.contains("-")) {
            throw new IllegalArgumentException(ERROR_MESSAGE);
        }

        if (cleaned.startsWith("+")) {
            cleaned = cleaned.substring(1).trim();
        }

        boolean hasDot = cleaned.contains(".");
        boolean hasComma = cleaned.contains(",");
        String normalizedNumber;

        if (hasDot && hasComma) {
            if (!ARGENTINE_THOUSANDS_WITH_COMMA_DECIMALS.matcher(cleaned).matches()) {
                throw new IllegalArgumentException(ERROR_MESSAGE);
            }
            normalizedNumber = cleaned.replace(".", "").replace(",", ".");
        } else if (hasComma) {
            if (!COMMA_DECIMALS_ONLY.matcher(cleaned).matches()) {
                throw new IllegalArgumentException(ERROR_MESSAGE);
            }
            normalizedNumber = cleaned.replace(",", ".");
        } else if (hasDot) {
            if (ARGENTINE_THOUSANDS_ONLY.matcher(cleaned).matches()) {
                normalizedNumber = cleaned.replace(".", "");
            } else if (DOT_DECIMALS_ONLY.matcher(cleaned).matches()) {
                normalizedNumber = cleaned;
            } else {
                throw new IllegalArgumentException(ERROR_MESSAGE);
            }
        } else {
            if (!DIGITS_ONLY.matcher(cleaned).matches()) {
                throw new IllegalArgumentException(ERROR_MESSAGE);
            }
            normalizedNumber = cleaned;
        }

        try {
            BigDecimal value = new BigDecimal(normalizedNumber).setScale(2, RoundingMode.HALF_UP);
            if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(MAX_PRICE) > 0) {
                throw new IllegalArgumentException(ERROR_MESSAGE);
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(ERROR_MESSAGE);
        }
    }
}
