package com.miliuna.api.order.service;

import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.gateway.CreatePreferenceCommand;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class OrderPricingService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final StoreMerchantRepository storeMerchantRepository;

    public OrderPricingService(StoreMerchantRepository storeMerchantRepository) {
        this.storeMerchantRepository = storeMerchantRepository;
    }

    public record PricedOrderItems(
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal totalAmount,
            List<OrderItem> items,
            List<CreatePreferenceCommand.PreferenceItem> preferenceItems
    ) {
    }

    public PricedOrderItems buildPricedOrderItems(
            UUID storeId,
            Map<UUID, Integer> quantitiesByProductId,
            Map<UUID, Product> productMap
    ) {
        Set<UUID> merchantIds = quantitiesByProductId.keySet().stream()
                .map(productMap::get)
                .filter(p -> p != null)
                .map(Product::getMerchantId)
                .collect(Collectors.toSet());

        Map<UUID, BigDecimal> commissionByMerchantId = storeMerchantRepository.findByStoreIdAndActiveTrue(storeId).stream()
                .filter(sm -> merchantIds.contains(sm.getMerchantId()))
                .collect(Collectors.toMap(
                        StoreMerchant::getMerchantId,
                        StoreMerchant::getCommissionPercentage,
                        (a, b) -> a
                ));

        BigDecimal subtotalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<OrderItem> orderItems = new ArrayList<>();
        List<CreatePreferenceCommand.PreferenceItem> preferenceItems = new ArrayList<>();

        for (Map.Entry<UUID, Integer> entry : quantitiesByProductId.entrySet()) {
            Product product = productMap.get(entry.getKey());
            int qty = entry.getValue();

            BigDecimal unitPrice = product.getUnitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineSubtotal = unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal commissionPct = commissionByMerchantId.getOrDefault(product.getMerchantId(), BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal storeCommission = lineSubtotal.multiply(commissionPct)
                    .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal merchantEarning = lineSubtotal.subtract(storeCommission).setScale(2, RoundingMode.HALF_UP);

            subtotalAmount = subtotalAmount.add(lineSubtotal);

            OrderItem orderItem = new OrderItem();
            orderItem.setProductId(product.getId());
            orderItem.setMerchantId(product.getMerchantId());
            orderItem.setProductNameSnapshot(product.getName());
            orderItem.setSkuSnapshot(product.getSku());
            orderItem.setQuantity(qty);
            orderItem.setUnitPriceSnapshot(unitPrice);
            orderItem.setCommissionPercentageSnapshot(commissionPct);
            orderItem.setSubtotalAmount(lineSubtotal);
            orderItem.setStoreCommissionAmount(storeCommission);
            orderItem.setMerchantEarningAmount(merchantEarning);
            orderItems.add(orderItem);

            preferenceItems.add(new CreatePreferenceCommand.PreferenceItem(
                    orderItem.getSkuSnapshot(),
                    orderItem.getProductNameSnapshot(),
                    orderItem.getQuantity(),
                    orderItem.getUnitPriceSnapshot()
            ));
        }

        BigDecimal normalizedSubtotal = subtotalAmount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal discountAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalAmount = normalizedSubtotal.subtract(discountAmount)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        return new PricedOrderItems(
                normalizedSubtotal,
                discountAmount,
                totalAmount,
                orderItems,
                preferenceItems
        );
    }
}
