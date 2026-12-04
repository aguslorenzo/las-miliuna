package com.miliuna.api.ledger.service;

import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.common.time.ArgentinaTime;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.ledger.domain.MerchantLedgerSpecifications;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class MerchantLedgerCsvService {

    private final MerchantLedgerEntryRepository ledgerRepository;
    private final StoreMerchantRepository storeMerchantRepository;

    public MerchantLedgerCsvService(
            MerchantLedgerEntryRepository ledgerRepository,
            StoreMerchantRepository storeMerchantRepository
    ) {
        this.ledgerRepository = ledgerRepository;
        this.storeMerchantRepository = storeMerchantRepository;
    }

    @Transactional(readOnly = true)
    public byte[] exportMerchantLedgerCsv(UUID storeId, UUID merchantId, LocalDate from, LocalDate to) {
        storeMerchantRepository.findByStoreIdAndMerchantId(storeId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("El emprendedor indicado no pertenece a la tienda."));

        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("La fecha 'from' no puede ser posterior a la fecha 'to'.");
        }

        Instant fromInclusive = from != null ? ArgentinaTime.startOfDayAr(from) : null;
        Instant toExclusive = to != null ? ArgentinaTime.startOfNextDayAr(to) : null;

        List<MerchantLedgerEntry> entries = ledgerRepository.findAll(
                MerchantLedgerSpecifications.forMerchantStatement(storeId, merchantId, null, fromInclusive, toExclusive),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            // UTF-8 BOM (0xEF, 0xBB, 0xBF) for Excel & WhatsApp readability
            baos.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});

            CSVFormat format = CSVFormat.DEFAULT.builder()
                    .setHeader("Fecha", "Tipo", "Descripción", "Monto")
                    .setRecordSeparator("\r\n")
                    .build();

            try (OutputStreamWriter writer = new OutputStreamWriter(baos, StandardCharsets.UTF_8);
                 CSVPrinter printer = new CSVPrinter(writer, format)) {
                for (MerchantLedgerEntry entry : entries) {
                    printer.printRecord(
                            ArgentinaTime.formatCsvDateTimeAr(entry.getCreatedAt()),
                            formatEntryTypeLabel(entry.getEntryType()),
                            entry.getDescription(),
                            entry.getAmount().setScale(2, RoundingMode.HALF_UP).toPlainString()
                    );
                }
                printer.flush();
            }
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el extracto CSV de cuenta corriente.", ex);
        }
    }

    private String formatEntryTypeLabel(LedgerEntryType entryType) {
        return switch (entryType) {
            case SALE_CREDIT -> "Venta";
            case SALE_REVERSAL -> "Anulación";
            case PAYOUT_DEBIT -> "Pago / Liquidación";
            case MANUAL_ADJUSTMENT -> "Ajuste manual";
        };
    }
}
