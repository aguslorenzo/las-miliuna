package com.miliuna.api.catalog.api.dto;

import java.util.UUID;

public record CsvImportSummaryResponse(
        UUID merchantId,
        String skuPrefix,
        boolean overwriteMode,
        int totalProcessedRows,
        int createdCount,
        int updatedCount
) {
}
