package com.miliuna.api.ledger.service;

import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.ledger.api.dto.MerchantLedgerEntryResponse;
import com.miliuna.api.ledger.api.dto.RegisterManualAdjustmentRequest;
import com.miliuna.api.ledger.api.dto.RegisterPayoutRequest;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderItem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class MerchantLedgerService {

    private final MerchantLedgerEntryRepository ledgerRepository;
    private final StoreMerchantRepository storeMerchantRepository;

    public MerchantLedgerService(
            MerchantLedgerEntryRepository ledgerRepository,
            StoreMerchantRepository storeMerchantRepository
    ) {
        this.ledgerRepository = ledgerRepository;
        this.storeMerchantRepository = storeMerchantRepository;
    }

    public record LedgerMutationResult(MerchantLedgerEntryResponse entry, boolean created) {
    }

    public void creditSaleForOrder(
            Order order,
            List<OrderItem> items,
            UUID actorUserId,
            String descriptionPrefix
    ) {
        Map<UUID, BigDecimal> netEarningsByMerchant = new LinkedHashMap<>();
        Map<UUID, BigDecimal> grossSubtotalByMerchant = new LinkedHashMap<>();

        for (OrderItem item : items) {
            netEarningsByMerchant.merge(
                    item.getMerchantId(),
                    item.getMerchantEarningAmount().setScale(2, RoundingMode.HALF_UP),
                    BigDecimal::add
            );
            grossSubtotalByMerchant.merge(
                    item.getMerchantId(),
                    item.getSubtotalAmount().setScale(2, RoundingMode.HALF_UP),
                    BigDecimal::add
            );
        }

        for (Map.Entry<UUID, BigDecimal> entry : netEarningsByMerchant.entrySet()) {
            UUID merchantId = entry.getKey();
            BigDecimal netAmount = entry.getValue().setScale(2, RoundingMode.HALF_UP);
            if (netAmount.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (ledgerRepository.existsByOrderIdAndMerchantIdAndEntryType(
                    order.getId(),
                    merchantId,
                    LedgerEntryType.SALE_CREDIT
            )) {
                continue;
            }

            BigDecimal grossAmount = grossSubtotalByMerchant.getOrDefault(merchantId, netAmount);
            BigDecimal commissionAmount = grossAmount.subtract(netAmount).setScale(2, RoundingMode.HALF_UP);

            MerchantLedgerEntry ledgerEntry = new MerchantLedgerEntry();
            ledgerEntry.setStoreId(order.getStoreId());
            ledgerEntry.setMerchantId(merchantId);
            ledgerEntry.setOrderId(order.getId());
            ledgerEntry.setEntryType(LedgerEntryType.SALE_CREDIT);
            ledgerEntry.setAmount(netAmount);
            ledgerEntry.setCreatedByUserId(actorUserId);
            ledgerEntry.setDescription(
                    descriptionPrefix
                            + " | Bruto: $" + grossAmount.toPlainString()
                            + " | Comisión tienda: -$" + commissionAmount.toPlainString()
                            + " | Neto acreditado: $" + netAmount.toPlainString() + ")"
            );
            ledgerRepository.saveAndFlush(ledgerEntry);
        }
    }

    public void reverseSaleForOrder(
            Order order,
            List<OrderItem> items,
            UUID actorUserId,
            String reason
    ) {
        Map<UUID, BigDecimal> netEarningsByMerchant = new LinkedHashMap<>();

        for (OrderItem item : items) {
            netEarningsByMerchant.merge(
                    item.getMerchantId(),
                    item.getMerchantEarningAmount().setScale(2, RoundingMode.HALF_UP),
                    BigDecimal::add
            );
        }

        String normalizedReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Anulación de venta";

        for (Map.Entry<UUID, BigDecimal> entry : netEarningsByMerchant.entrySet()) {
            UUID merchantId = entry.getKey();
            BigDecimal netAmount = entry.getValue().setScale(2, RoundingMode.HALF_UP);
            if (netAmount.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            boolean hasPriorSaleCredit = ledgerRepository.existsByOrderIdAndMerchantIdAndEntryType(
                    order.getId(),
                    merchantId,
                    LedgerEntryType.SALE_CREDIT
            );
            if (!hasPriorSaleCredit) {
                continue;
            }
            if (ledgerRepository.existsByOrderIdAndMerchantIdAndEntryType(
                    order.getId(),
                    merchantId,
                    LedgerEntryType.SALE_REVERSAL
            )) {
                continue;
            }

            MerchantLedgerEntry reversalEntry = new MerchantLedgerEntry();
            reversalEntry.setStoreId(order.getStoreId());
            reversalEntry.setMerchantId(merchantId);
            reversalEntry.setOrderId(order.getId());
            reversalEntry.setEntryType(LedgerEntryType.SALE_REVERSAL);
            reversalEntry.setAmount(netAmount.negate());
            reversalEntry.setCreatedByUserId(actorUserId);
            reversalEntry.setDescription(
                    "Reversa por anulación orden #" + order.getOrderNumber()
                            + " (Motivo: " + normalizedReason
                            + " | Neto revertido: -$" + netAmount.toPlainString() + ")"
            );
            ledgerRepository.saveAndFlush(reversalEntry);
        }
    }

    @Transactional
    public LedgerMutationResult registerPayout(
            UUID storeId,
            UUID merchantId,
            UUID actorUserId,
            RegisterPayoutRequest request
    ) {
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto a liquidar debe ser mayor a cero.");
        }

        storeMerchantRepository.findByStoreIdAndMerchantIdForUpdate(storeId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("El emprendedor indicado no pertenece a la tienda."));

        String normalizedIdempotencyKey = normalizeBlankToNull(request.idempotencyKey());
        if (normalizedIdempotencyKey != null) {
            Optional<MerchantLedgerEntry> existing = ledgerRepository.findByStoreIdAndMerchantIdAndIdempotencyKey(
                    storeId,
                    merchantId,
                    normalizedIdempotencyKey
            );
            if (existing.isPresent()) {
                return new LedgerMutationResult(MerchantLedgerEntryResponse.from(existing.get()), false);
            }
        }

        BigDecimal payoutAmount = request.amount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal currentBalance = ledgerRepository.sumBalanceByStoreIdAndMerchantId(storeId, merchantId)
                .setScale(2, RoundingMode.HALF_UP);

        if (payoutAmount.compareTo(currentBalance) > 0) {
            throw new BusinessConflictException(
                    "El monto a liquidar ($" + payoutAmount.toPlainString()
                            + ") supera el saldo disponible del emprendedor ($" + currentBalance.toPlainString() + ")."
            );
        }

        String normalizedNotes = normalizeBlankToNull(request.notes());
        String description = normalizedNotes != null
                ? "Liquidación a emprendedor: " + normalizedNotes
                : "Liquidación de saldo a emprendedor";

        MerchantLedgerEntry entry = new MerchantLedgerEntry();
        entry.setStoreId(storeId);
        entry.setMerchantId(merchantId);
        entry.setEntryType(LedgerEntryType.PAYOUT_DEBIT);
        entry.setAmount(payoutAmount.negate());
        entry.setDescription(description);
        entry.setIdempotencyKey(normalizedIdempotencyKey);
        entry.setCreatedByUserId(actorUserId);

        MerchantLedgerEntry saved = ledgerRepository.saveAndFlush(entry);
        return new LedgerMutationResult(MerchantLedgerEntryResponse.from(saved), true);
    }

    @Transactional
    public LedgerMutationResult registerManualAdjustment(
            UUID storeId,
            UUID merchantId,
            UUID actorUserId,
            RegisterManualAdjustmentRequest request
    ) {
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) == 0) {
            throw new IllegalArgumentException("El monto del ajuste manual no puede ser cero.");
        }
        String normalizedReason = normalizeBlankToNull(request.reason());
        if (normalizedReason == null) {
            throw new IllegalArgumentException("El motivo del ajuste manual es obligatorio.");
        }

        storeMerchantRepository.findByStoreIdAndMerchantIdForUpdate(storeId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("El emprendedor indicado no pertenece a la tienda."));

        String normalizedIdempotencyKey = normalizeBlankToNull(request.idempotencyKey());
        if (normalizedIdempotencyKey != null) {
            Optional<MerchantLedgerEntry> existing = ledgerRepository.findByStoreIdAndMerchantIdAndIdempotencyKey(
                    storeId,
                    merchantId,
                    normalizedIdempotencyKey
            );
            if (existing.isPresent()) {
                return new LedgerMutationResult(MerchantLedgerEntryResponse.from(existing.get()), false);
            }
        }

        BigDecimal adjustmentAmount = request.amount().setScale(2, RoundingMode.HALF_UP);

        MerchantLedgerEntry entry = new MerchantLedgerEntry();
        entry.setStoreId(storeId);
        entry.setMerchantId(merchantId);
        entry.setEntryType(LedgerEntryType.MANUAL_ADJUSTMENT);
        entry.setAmount(adjustmentAmount);
        entry.setDescription(normalizedReason);
        entry.setIdempotencyKey(normalizedIdempotencyKey);
        entry.setCreatedByUserId(actorUserId);

        MerchantLedgerEntry saved = ledgerRepository.saveAndFlush(entry);
        return new LedgerMutationResult(MerchantLedgerEntryResponse.from(saved), true);
    }

    private String normalizeBlankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
