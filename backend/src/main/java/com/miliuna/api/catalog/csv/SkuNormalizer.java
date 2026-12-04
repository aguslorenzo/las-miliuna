package com.miliuna.api.catalog.csv;

import java.util.Locale;
import java.util.regex.Pattern;

public final class SkuNormalizer {

    private static final Pattern PREFIX_PATTERN = Pattern.compile("^[A-Z0-9]{1,20}$");

    private SkuNormalizer() {
    }

    public static String normalizePrefix(String rawPrefix) {
        if (rawPrefix == null) {
            throw new IllegalArgumentException("El prefijo de SKU es obligatorio");
        }
        String cleaned = rawPrefix.trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("-+$", "")
                .trim();

        if (!PREFIX_PATTERN.matcher(cleaned).matches()) {
            throw new IllegalArgumentException(
                    "El prefijo de SKU debe contener solo letras y números (1 a 20 caracteres)"
            );
        }
        return cleaned;
    }

    public static String normalizeProductSku(String merchantSkuPrefix, String rawSku) {
        String normalizedPrefix = normalizePrefix(merchantSkuPrefix);
        if (rawSku == null || rawSku.isBlank()) {
            throw new IllegalArgumentException("El código (SKU) del producto es obligatorio");
        }

        String cleanedCode = rawSku.trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", "-");

        if (cleanedCode.isEmpty() || cleanedCode.equals("-")) {
            throw new IllegalArgumentException("El código (SKU) del producto es inválido");
        }

        String expectedHead = normalizedPrefix + "-";
        if (cleanedCode.startsWith(expectedHead)) {
            String suffix = cleanedCode.substring(expectedHead.length()).trim();
            if (suffix.isEmpty()) {
                throw new IllegalArgumentException("El código (SKU) del producto no puede contener únicamente el prefijo");
            }
            return expectedHead + suffix;
        }

        if (cleanedCode.startsWith("-")) {
            cleanedCode = cleanedCode.replaceAll("^-+", "");
        }
        if (cleanedCode.isEmpty()) {
            throw new IllegalArgumentException("El código (SKU) del producto es inválido");
        }

        String fullSku = expectedHead + cleanedCode;
        if (fullSku.length() > 80) {
            throw new IllegalArgumentException("El código (SKU) normalizado supera el máximo de 80 caracteres");
        }
        return fullSku;
    }
}
