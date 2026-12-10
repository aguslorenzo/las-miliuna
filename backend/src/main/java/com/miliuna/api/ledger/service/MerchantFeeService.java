package com.miliuna.api.ledger.service;

import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.common.time.ArgentinaTime;
import com.miliuna.api.ledger.api.dto.MerchantFeePaymentResponse;
import com.miliuna.api.ledger.api.dto.MerchantFeeStatusResponse;
import com.miliuna.api.ledger.api.dto.PayMerchantFeeRequest;
import com.miliuna.api.ledger.domain.FeeStatus;
import com.miliuna.api.ledger.domain.MerchantFeePayment;
import com.miliuna.api.ledger.domain.MerchantFeePaymentRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MerchantFeeService {

    private static final int DEFAULT_FEE_DUE_DAY = 10;

    private final StoreMerchantRepository storeMerchantRepository;
    private final MerchantRepository merchantRepository;
    private final MerchantFeePaymentRepository feePaymentRepository;

    public MerchantFeeService(
            StoreMerchantRepository storeMerchantRepository,
            MerchantRepository merchantRepository,
            MerchantFeePaymentRepository feePaymentRepository
    ) {
        this.storeMerchantRepository = storeMerchantRepository;
        this.merchantRepository = merchantRepository;
        this.feePaymentRepository = feePaymentRepository;
    }

    @Transactional(readOnly = true)
    public List<MerchantFeeStatusResponse> listFeesForPeriod(UUID storeId, String periodParam) {
        YearMonth period = resolvePeriod(periodParam);
        return listFeesForYearMonth(storeId, period);
    }

    @Transactional(readOnly = true)
    public List<MerchantFeeStatusResponse> listFeesForYearMonth(UUID storeId, YearMonth period) {
        String billingPeriod = period.toString();
        LocalDate todayAr = ArgentinaTime.todayAr();

        List<StoreMerchant> allStoreMerchants = storeMerchantRepository.findByStoreIdOrderByCreatedAtDesc(storeId);
        List<MerchantFeePayment> payments = feePaymentRepository.findByStoreIdAndBillingPeriod(storeId, billingPeriod);

        Map<UUID, MerchantFeePayment> paymentByMerchantId = new HashMap<>();
        for (MerchantFeePayment payment : payments) {
            paymentByMerchantId.put(payment.getMerchantId(), payment);
        }

        // Union: active merchants with monthly_rent_amount > 0 + any merchant (even inactive) with payment in that period
        List<StoreMerchant> includedMerchants = allStoreMerchants.stream()
                .filter(sm -> (sm.isActive() && sm.getMonthlyRentAmount() != null
                        && sm.getMonthlyRentAmount().compareTo(BigDecimal.ZERO) > 0)
                        || paymentByMerchantId.containsKey(sm.getMerchantId()))
                .toList();

        if (includedMerchants.isEmpty()) {
            return List.of();
        }

        Set<UUID> merchantIds = includedMerchants.stream()
                .map(StoreMerchant::getMerchantId)
                .collect(Collectors.toSet());

        Map<UUID, Merchant> merchantById = merchantRepository.findAllById(merchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, m -> m));

        List<MerchantFeeStatusResponse> responses = new ArrayList<>(includedMerchants.size());
        for (StoreMerchant sm : includedMerchants) {
            int rawDueDay = sm.getFeeDueDay() != null ? sm.getFeeDueDay() : DEFAULT_FEE_DUE_DAY;
            int clampedDueDay = Math.min(Math.max(rawDueDay, 1), period.lengthOfMonth());
            LocalDate dueDate = period.atDay(clampedDueDay);

            MerchantFeePayment payment = paymentByMerchantId.get(sm.getMerchantId());
            FeeStatus status;
            if (payment != null) {
                status = FeeStatus.PAID;
            } else if (todayAr.isAfter(dueDate)) {
                status = FeeStatus.OVERDUE;
            } else {
                status = FeeStatus.PENDING;
            }

            BigDecimal expectedAmount = (sm.getMonthlyRentAmount() != null ? sm.getMonthlyRentAmount() : BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);

            Merchant merchant = merchantById.get(sm.getMerchantId());
            String displayName = merchant != null ? merchant.getDisplayName() : "Emprendedor";
            String contactPhone = merchant != null ? merchant.getContactPhone() : null;

            responses.add(new MerchantFeeStatusResponse(
                    sm.getMerchantId(),
                    displayName,
                    sm.getSkuPrefix(),
                    contactPhone,
                    sm.isActive(),
                    billingPeriod,
                    expectedAmount,
                    dueDate,
                    status,
                    payment != null ? payment.getId() : null,
                    payment != null ? payment.getAmount().setScale(2, RoundingMode.HALF_UP) : null,
                    payment != null ? payment.getPaymentMethod() : null,
                    payment != null ? payment.getPaidAt() : null,
                    payment != null ? payment.getNotes() : null,
                    payment != null ? payment.getCreatedByUserId() : null
            ));
        }

        responses.sort(Comparator
                .comparingInt((MerchantFeeStatusResponse r) -> statusSortOrder(r.status()))
                .thenComparing(MerchantFeeStatusResponse::merchantDisplayName, String.CASE_INSENSITIVE_ORDER));

        return responses;
    }

    @Transactional
    public MerchantFeePaymentResponse payFee(
            UUID storeId,
            UUID merchantId,
            UUID actorUserId,
            PayMerchantFeeRequest request
    ) {
        YearMonth period = resolvePeriod(request.billingPeriod());
        String billingPeriod = period.toString();

        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto de la cuota debe ser mayor a cero.");
        }

        storeMerchantRepository.findByStoreIdAndMerchantIdForUpdate(storeId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("El emprendedor indicado no pertenece a la tienda."));

        if (feePaymentRepository.existsByStoreIdAndMerchantIdAndBillingPeriod(storeId, merchantId, billingPeriod)) {
            throw new BusinessConflictException(
                    "La cuota del período " + billingPeriod + " ya fue registrada para este emprendedor."
            );
        }

        MerchantFeePayment payment = new MerchantFeePayment();
        payment.setStoreId(storeId);
        payment.setMerchantId(merchantId);
        payment.setBillingPeriod(billingPeriod);
        payment.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
        payment.setPaymentMethod(request.paymentMethod());
        payment.setNotes(request.notes() != null && !request.notes().isBlank() ? request.notes().trim() : null);
        payment.setCreatedByUserId(actorUserId);

        MerchantFeePayment saved = feePaymentRepository.saveAndFlush(payment);
        return MerchantFeePaymentResponse.from(saved);
    }

    private YearMonth resolvePeriod(String periodParam) {
        if (periodParam == null || periodParam.isBlank()) {
            return ArgentinaTime.currentYearMonthAr();
        }
        try {
            return YearMonth.parse(periodParam.trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("El parámetro 'period' debe tener formato válido YYYY-MM.");
        }
    }

    private int statusSortOrder(FeeStatus status) {
        return switch (status) {
            case OVERDUE -> 0;
            case PENDING -> 1;
            case PAID -> 2;
        };
    }
}
