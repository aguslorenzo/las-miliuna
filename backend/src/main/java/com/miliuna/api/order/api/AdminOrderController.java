package com.miliuna.api.order.api;

import com.miliuna.api.order.api.dto.AdminOrderDetailResponse;
import com.miliuna.api.order.api.dto.AdminOrderSummaryResponse;
import com.miliuna.api.order.api.dto.CancelOrderRequest;
import com.miliuna.api.order.api.dto.ConfirmOrderPaymentRequest;
import com.miliuna.api.order.api.dto.UpdateOrderStatusRequest;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.service.AdminOrderOperationService;
import com.miliuna.api.order.service.AdminOrderQueryService;
import com.miliuna.api.order.service.MercadoPagoSyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/orders")
@Tag(name = "Admin Orders", description = "Bandeja operativa de órdenes, cobro de reservas IG Live, despacho y anulaciones")
public class AdminOrderController {

    private final AdminOrderQueryService adminOrderQueryService;
    private final AdminOrderOperationService adminOrderOperationService;
    private final MercadoPagoSyncService mercadoPagoSyncService;

    public AdminOrderController(
            AdminOrderQueryService adminOrderQueryService,
            AdminOrderOperationService adminOrderOperationService,
            MercadoPagoSyncService mercadoPagoSyncService
    ) {
        this.adminOrderQueryService = adminOrderQueryService;
        this.adminOrderOperationService = adminOrderOperationService;
        this.mercadoPagoSyncService = mercadoPagoSyncService;
    }

    @GetMapping
    @Operation(summary = "Listar órdenes paginadas y filtrables de la tienda")
    public ResponseEntity<Page<AdminOrderSummaryResponse>> listOrders(
            @RequestParam(required = false) OrderChannel channel,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(adminOrderQueryService.listOrders(channel, status, q, from, to, pageable));
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Consultar detalle completo de una orden de la tienda")
    public ResponseEntity<AdminOrderDetailResponse> getOrderDetail(@PathVariable UUID orderId) {
        return ResponseEntity.ok(adminOrderQueryService.getOrderDetail(orderId));
    }

    @PatchMapping("/{orderId}/status")
    @Operation(summary = "Actualizar estado operativo de una orden (despacho y resolución manual de conflictos)")
    public ResponseEntity<AdminOrderDetailResponse> updateStatus(
            @PathVariable UUID orderId,
            @Valid @RequestBody UpdateOrderStatusRequest request
    ) {
        return ResponseEntity.ok(adminOrderOperationService.updateStatus(orderId, request));
    }

    @PostMapping("/{orderId}/confirm-payment")
    @Operation(summary = "Confirmar cobro de una reserva IG Live y acreditar venta en cuenta corriente")
    public ResponseEntity<AdminOrderDetailResponse> confirmPayment(
            @PathVariable UUID orderId,
            @Valid @RequestBody ConfirmOrderPaymentRequest request
    ) {
        return ResponseEntity.ok(adminOrderOperationService.confirmPayment(orderId, request));
    }

    @PostMapping("/{orderId}/cancel")
    @Operation(summary = "Cancelar reserva IG Live o anular venta POS / IG Live con contra-asiento SALE_REVERSAL")
    public ResponseEntity<AdminOrderDetailResponse> cancelOrder(
            @PathVariable UUID orderId,
            @Valid @RequestBody(required = false) CancelOrderRequest request
    ) {
        return ResponseEntity.ok(adminOrderOperationService.cancelOrder(orderId, request));
    }

    @PostMapping("/{orderId}/sync-payment")
    @Operation(summary = "Verificar y reconciliar el estado del pago de una orden web directamente contra MercadoPago")
    public ResponseEntity<AdminOrderDetailResponse> syncOrderPayment(@PathVariable UUID orderId) {
        return ResponseEntity.ok(mercadoPagoSyncService.syncAdminOrderPayment(orderId));
    }
}
