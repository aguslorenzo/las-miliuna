package com.miliuna.api.dashboard.api;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.dashboard.api.dto.AdminDashboardRankingsResponse;
import com.miliuna.api.dashboard.api.dto.AdminDashboardSummaryResponse;
import com.miliuna.api.dashboard.service.AdminDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@Tag(name = "Admin Dashboard", description = "Métricas financieras percibidas en horario Argentina, alertas operativas y rankings")
public class AdminDashboardController {

    private final AdminDashboardService dashboardService;
    private final StoreContextResolver storeContextResolver;

    public AdminDashboardController(
            AdminDashboardService dashboardService,
            StoreContextResolver storeContextResolver
    ) {
        this.dashboardService = dashboardService;
        this.storeContextResolver = storeContextResolver;
    }

    @GetMapping("/summary")
    @Operation(summary = "Obtener resumen financiero percibido, serie diaria continua y alertas operativas en tiempo real")
    public ResponseEntity<AdminDashboardSummaryResponse> getSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        return ResponseEntity.ok(dashboardService.getSummary(storeId, from, to));
    }

    @GetMapping("/rankings")
    @Operation(summary = "Obtener ranking de emprendedores y top productos vendidos en el período")
    public ResponseEntity<AdminDashboardRankingsResponse> getRankings(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "10") int limit
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        return ResponseEntity.ok(dashboardService.getRankings(storeId, from, to, limit));
    }
}
