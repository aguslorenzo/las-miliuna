package com.miliuna.api.order.service;

import com.miliuna.api.order.domain.OrderRepository;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class OrderNumberGenerator {

    public static final String PREFIX_WEB = "WEB";
    public static final String PREFIX_POS = "POS";
    public static final String PREFIX_IG_LIVE = "IGL";

    private static final ZoneId AR_ZONE = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final DateTimeFormatter ORDER_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final OrderRepository orderRepository;

    public OrderNumberGenerator(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public String generateUniqueOrderNumber(UUID storeId, String prefix) {
        String datePart = ORDER_DATE_FMT.format(LocalDate.now(AR_ZONE));
        for (int attempt = 0; attempt < 10; attempt++) {
            byte[] rand = new byte[3];
            SECURE_RANDOM.nextBytes(rand);
            String suffix = HexFormat.of().withUpperCase().formatHex(rand);
            String candidate = prefix + "-" + datePart + "-" + suffix;
            if (orderRepository.findByStoreIdAndOrderNumber(storeId, candidate).isEmpty()) {
                return candidate;
            }
        }
        return prefix + "-" + datePart + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
