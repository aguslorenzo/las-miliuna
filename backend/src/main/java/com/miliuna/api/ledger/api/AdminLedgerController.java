package com.miliuna.api.ledger.api;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.ledger.api.dto.MerchantBalanceResponse;
import com.miliuna.api.ledger.api.dto.MerchantLedgerEntryResponse;
import com.miliuna.api.ledger.api.dto.MerchantLedgerStatementResponse;
import com.miliuna.api.ledger.api.dto.RegisterManualAdjustmentRequest;
import com.miliuna.api.ledger.api.dto.RegisterPayoutRequest;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.service.MerchantLedgerCsvService;
import com.miliuna.api.ledger.service.MerchantLedgerQueryService;
import com.miliuna.api.ledger.service.MerchantLedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin Merchant Ledger", description = "Cuenta corriente, liquidaciones, ajustes manuales y exportación CSV de emprendedores")
public class AdminLedgerController {

    private final MerchantLedgerQueryService ledgerQueryService;
    private final MerchantLedgerService ledgerService;
    private final MerchantLedgerCsvService ledgerCsvService;
    private final StoreContextResolver storeContextResolver;

    public AdminLedgerController(
            MerchantLedgerQueryService ledgerQueryService,
            MerchantLedgerService ledgerService,
            MerchantLedgerCsvService ledgerCsvService,
            StoreContextResolver storeContextResolver
    ) {
        this.ledgerQueryService = ledgerQueryService;
        this.ledgerService = ledgerService;
        this.ledgerCsvService = ledgerCsvService;
        this.storeContextResolver = storeContextResolver;
    }

    @GetMapping("/ledger/balances")
    @Operation(summary = "Listar saldos consolidados por emprendedor (activos e inactivos con saldo pendiente)")
    public ResponseEntity<List<MerchantBalanceResponse>> getBalances() {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        return ResponseEntity.ok(ledgerQueryService.getStoreBalances(storeId));
    }

    @GetMapping("/merchants/{merchantId}/ledger")
    @Operation(summary = "Consultar extracto paginado de cuenta corriente de un emprendedor")
    public ResponseEntity<MerchantLedgerStatementResponse> getMerchantStatement(
            @PathVariable UUID merchantId,
            @RequestParam(required = false) LedgerEntryType entryType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        return ResponseEntity.ok(
                ledgerQueryService.getMerchantStatement(storeId, merchantId, entryType, from, to, pageable)
        );
    }

    @PostMapping("/merchants/{merchantId}/ledger/payouts")
    @Operation(summary = "Registrar una liquidación (PAYOUT_DEBIT) a un emprendedor con control de sobre-giro e idempotencia")
    public ResponseEntity<MerchantLedgerEntryResponse> registerPayout(
            @PathVariable UUID merchantId,
            @Valid @RequestBody RegisterPayoutRequest request
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        UUID actorUserId = storeContextResolver.resolveAdminUserId();
        MerchantLedgerService.LedgerMutationResult result = ledgerService.registerPayout(
                storeId,
                merchantId,
                actorUserId,
                request
        );
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.entry());
    }

    @PostMapping("/merchants/{merchantId}/ledger/adjustments")
    @Operation(summary = "Registrar un ajuste manual (MANUAL_ADJUSTMENT) positivo o negativo auditado")
    public ResponseEntity<MerchantLedgerEntryResponse> registerAdjustment(
            @PathVariable UUID merchantId,
            @Valid @RequestBody RegisterManualAdjustmentRequest request
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        UUID actorUserId = storeContextResolver.resolveAdminUserId();
        MerchantLedgerService.LedgerMutationResult result = ledgerService.registerManualAdjustment(
                storeId,
                merchantId,
                actorUserId,
                request
        );
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.entry());
    }

    @GetMapping("/merchants/{merchantId}/ledger/export")
    @Operation(summary = "Exportar extracto de cuenta corriente en CSV UTF-8 con BOM y fechas en horario Argentina")
    public ResponseEntity<byte[]> exportLedgerCsv(
            @PathVariable UUID merchantId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        byte[] csvBytes = ledgerCsvService.exportMerchantLedgerCsv(storeId, merchantId, from, to);
        String filename = "extracto-emprendedor-" + merchantId + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(csvBytes);
    }
}
