package com.miliuna.api.pos.api;

import com.miliuna.api.pos.api.dto.CreatePosReservationRequest;
import com.miliuna.api.pos.api.dto.CreatePosSaleRequest;
import com.miliuna.api.pos.api.dto.PosOrderResponse;
import com.miliuna.api.pos.service.PosReservationService;
import com.miliuna.api.pos.service.PosSaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/pos")
@Tag(name = "Admin POS", description = "Operación diaria de caja presencial (POS) y reservas de IG Live")
public class PosOrderController {

    private final PosSaleService posSaleService;
    private final PosReservationService posReservationService;

    public PosOrderController(
            PosSaleService posSaleService,
            PosReservationService posReservationService
    ) {
        this.posSaleService = posSaleService;
        this.posReservationService = posReservationService;
    }

    @PostMapping("/sales")
    @Operation(summary = "Registrar venta presencial inmediata en caja POS con acreditación neta en cuenta corriente")
    public ResponseEntity<PosOrderResponse> createSale(@Valid @RequestBody CreatePosSaleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(posSaleService.createSale(request));
    }

    @PostMapping("/reservations")
    @Operation(summary = "Registrar reserva de IG Live / WhatsApp moviendo stock a reservado sin acreditar ledger")
    public ResponseEntity<PosOrderResponse> createReservation(
            @Valid @RequestBody CreatePosReservationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(posReservationService.createReservation(request));
    }
}
