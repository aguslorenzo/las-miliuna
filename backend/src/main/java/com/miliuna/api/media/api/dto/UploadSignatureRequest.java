package com.miliuna.api.media.api.dto;

import com.miliuna.api.media.domain.MediaUploadTarget;
import jakarta.validation.constraints.NotNull;

public record UploadSignatureRequest(
        @NotNull(message = "El destino de la imagen (target) es obligatorio (products o merchants)")
        MediaUploadTarget target
) {
}
