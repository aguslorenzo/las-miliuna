package com.miliuna.api.catalog.api;

import com.miliuna.api.catalog.api.dto.CsvImportSummaryResponse;
import com.miliuna.api.catalog.csv.MerchantCatalogCsvService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/merchants/{merchantId}/catalog/csv")
@Tag(name = "Admin Merchant CSV", description = "Exportación e importación masiva CSV de catálogo por emprendedor")
public class AdminMerchantCsvController {

    private final MerchantCatalogCsvService merchantCatalogCsvService;

    public AdminMerchantCsvController(MerchantCatalogCsvService merchantCatalogCsvService) {
        this.merchantCatalogCsvService = merchantCatalogCsvService;
    }

    @GetMapping
    @Operation(summary = "Exportar el catálogo activo del emprendedor en CSV UTF-8 con BOM compatible con Excel")
    public ResponseEntity<byte[]> exportCsv(@PathVariable UUID merchantId) {
        byte[] csvBytes = merchantCatalogCsvService.exportMerchantCatalogCsv(merchantId);
        String filename = "catalogo-emprendedor-" + merchantId + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(csvBytes);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Importar planilla CSV de productos para el emprendedor (transaccional todo-o-nada)")
    public ResponseEntity<CsvImportSummaryResponse> importCsv(
            @PathVariable UUID merchantId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(name = "overwriteMode", defaultValue = "false") boolean overwriteMode
    ) {
        return ResponseEntity.ok(
                merchantCatalogCsvService.importMerchantCatalogCsv(merchantId, file, overwriteMode)
        );
    }
}
