package com.miliuna.api.ledger.api;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.ledger.api.dto.MerchantFeePaymentResponse;
import com.miliuna.api.ledger.api.dto.MerchantFeeStatusResponse;
import com.miliuna.api.ledger.api.dto.PayMerchantFeeRequest;
import com.miliuna.api.ledger.service.MerchantFeeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin Monthly Fees", description = "Control de cuotas mensuales de alquiler de espacio independientes del ledger de ventas")
public class AdminFeeController {

    private final MerchantFeeService merchantFeeService;
    private final StoreContextResolver storeContextResolver;

    public AdminFeeController(
            MerchantFeeService merchantFeeService,
            StoreContextResolver storeContextResolver
    ) {
        this.merchantFeeService = merchantFeeService;
        this.storeContextResolver = storeContextResolver;
    }

    @GetMapping("/fees")
    @Operation(summary = "Listar estado de cuotas mensuales de emprendedores para un período YYYY-MM (default mes actual AR)")
    public ResponseEntity<List<MerchantFeeStatusResponse>> listFees(
            @RequestParam(required = false) String period
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        return ResponseEntity.ok(merchantFeeService.listFeesForPeriod(storeId, period));
    }

    @PostMapping("/merchants/{merchantId}/fees/pay")
    @Operation(summary = "Registrar cobro de cuota mensual de alquiler sin impactar la cuenta corriente de ventas")
    public ResponseEntity<MerchantFeePaymentResponse> payFee(
            @PathVariable UUID merchantId,
            @Valid @RequestBody PayMerchantFeeRequest request
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        UUID actorUserId = storeContextResolver.resolveAdminUserId();
        MerchantFeePaymentResponse response = merchantFeeService.payFee(storeId, merchantId, actorUserId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
