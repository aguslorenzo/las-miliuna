package com.miliuna.api.store.api.dto;

import com.miliuna.api.store.domain.OperationalMode;
import jakarta.validation.constraints.NotNull;

public record UpdateOperationalModeRequest(
        @NotNull(message = "El modo operativo es obligatorio")
        OperationalMode operationalMode
) {
}
