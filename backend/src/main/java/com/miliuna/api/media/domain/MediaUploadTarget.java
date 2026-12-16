package com.miliuna.api.media.domain;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

public enum MediaUploadTarget {
    PRODUCTS("products"),
    MERCHANTS("merchants");

    private final String folderSegment;

    MediaUploadTarget(String folderSegment) {
        this.folderSegment = folderSegment;
    }

    public String folderSegment() {
        return folderSegment;
    }

    @JsonCreator
    public static MediaUploadTarget fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (MediaUploadTarget target : values()) {
            if (target.folderSegment.equals(normalized) || target.name().equalsIgnoreCase(normalized)) {
                return target;
            }
        }
        throw new IllegalArgumentException(
                "Destino de carga inválido: '" + raw + "'. Valores permitidos: products, merchants."
        );
    }
}
