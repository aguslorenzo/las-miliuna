package com.miliuna.api.ledger.service;

import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.common.time.ArgentinaTime;
import com.miliuna.api.ledger.api.dto.MerchantBalanceResponse;
import com.miliuna.api.ledger.api.dto.MerchantLedgerEntryResponse;
import com.miliuna.api.ledger.api.dto.MerchantLedgerStatementResponse;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.ledger.domain.MerchantLedgerSpecifications;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

@Service
public class MerchantLedgerQueryService {

    private final MerchantLedgerEntryRepository ledgerRepository;
    private final StoreMerchantRepository storeMerchantRepository;
    private final MerchantRepository merchantRepository;

    public MerchantLedgerQueryService(
            MerchantLedgerEntryRepository ledgerRepository,
            StoreMerchantRepository storeMerchantRepository,
            MerchantRepository merchantRepository
    ) {
        this.ledgerRepository = ledgerRepository;
        this.storeMerchantRepository = storeMerchantRepository;
        this.merchantRepository = merchantRepository;
    }

    @Transactional(readOnly = true)
    public List<MerchantBalanceResponse> getStoreBalances(UUID storeId) {
        YearMonth currentMonthAr = ArgentinaTime.currentYearMonthAr();
        Instant monthStart = ArgentinaTime.startOfDayAr(currentMonthAr.atDay(1));
        Instant nextMonthStart = ArgentinaTime.startOfDayAr(currentMonthAr.plusMonths(1).atDay(1));

        return ledgerRepository.findStoreMerchantBalances(storeId, monthStart, nextMonthStart).stream()
                .map(row -> new MerchantBalanceResponse(
                        row.getMerchantId(),
                        row.getMerchantDisplayName(),
                        row.getSkuPrefix(),
                        row.isActive(),
                        scaleMoney(row.getCurrentBalance()),
                        scaleMoney(row.getCurrentMonthCredited()),
                        scaleMoney(row.getTotalPaidOut()),
                        row.getLastPayoutAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public MerchantLedgerStatementResponse getMerchantStatement(
            UUID storeId,
            UUID merchantId,
            LedgerEntryType entryType,
            LocalDate from,
            LocalDate to,
            Pageable pageable
    ) {
        storeMerchantRepository.findByStoreIdAndMerchantId(storeId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("El emprendedor indicado no pertenece a la tienda."));

        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("La fecha 'from' no puede ser posterior a la fecha 'to'.");
        }

        String displayName = merchantRepository.findById(merchantId)
                .map(Merchant::getDisplayName)
                .orElse("Emprendedor");

        Instant fromInclusive = from != null ? ArgentinaTime.startOfDayAr(from) : null;
        Instant toExclusive = to != null ? ArgentinaTime.startOfNextDayAr(to) : null;

        Pageable effectivePageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<MerchantLedgerEntry> page = ledgerRepository.findAll(
                MerchantLedgerSpecifications.forMerchantStatement(storeId, merchantId, entryType, fromInclusive, toExclusive),
                effectivePageable
        );

        BigDecimal currentBalance = scaleMoney(ledgerRepository.sumBalanceByStoreIdAndMerchantId(storeId, merchantId));

        return new MerchantLedgerStatementResponse(
                merchantId,
                displayName,
                currentBalance,
                page.getContent().stream().map(MerchantLedgerEntryResponse::from).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    private BigDecimal scaleMoney(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
