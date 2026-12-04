package com.miliuna.api.ledger.service;

import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderItem;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MerchantLedgerServiceTest {

    private final MerchantLedgerEntryRepository repository = Mockito.mock(MerchantLedgerEntryRepository.class);
    private final StoreMerchantRepository storeMerchantRepository = Mockito.mock(StoreMerchantRepository.class);
    private final MerchantLedgerService service = new MerchantLedgerService(repository, storeMerchantRepository);

    @Test
    void shouldNotCreateOrphanReversalWhenNoPriorSaleCreditExists() {
        UUID orderId = UUID.randomUUID();
        UUID merchantId = UUID.randomUUID();
        Order order = buildOrder(orderId);
        OrderItem item = buildItem(merchantId, "9000.00", "10000.00");

        when(repository.existsByOrderIdAndMerchantIdAndEntryType(orderId, merchantId, LedgerEntryType.SALE_CREDIT))
                .thenReturn(false);

        service.reverseSaleForOrder(order, List.of(item), UUID.randomUUID(), "Error de caja");

        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void shouldCreateNegativeSaleReversalIdempotentlyWhenPriorSaleCreditExists() {
        UUID orderId = UUID.randomUUID();
        UUID merchantId = UUID.randomUUID();
        UUID actorUserId = UUID.randomUUID();
        Order order = buildOrder(orderId);
        OrderItem item = buildItem(merchantId, "9000.00", "10000.00");

        when(repository.existsByOrderIdAndMerchantIdAndEntryType(orderId, merchantId, LedgerEntryType.SALE_CREDIT))
                .thenReturn(true);
        when(repository.existsByOrderIdAndMerchantIdAndEntryType(orderId, merchantId, LedgerEntryType.SALE_REVERSAL))
                .thenReturn(false, true);

        service.reverseSaleForOrder(order, List.of(item), actorUserId, "Error de cobro");
        service.reverseSaleForOrder(order, List.of(item), actorUserId, "Error de cobro");

        ArgumentCaptor<MerchantLedgerEntry> captor = ArgumentCaptor.forClass(MerchantLedgerEntry.class);
        verify(repository, times(1)).saveAndFlush(captor.capture());

        MerchantLedgerEntry saved = captor.getValue();
        assertThat(saved.getEntryType()).isEqualTo(LedgerEntryType.SALE_REVERSAL);
        assertThat(saved.getAmount()).isEqualByComparingTo("-9000.00");
        assertThat(saved.getCreatedByUserId()).isEqualTo(actorUserId);
        assertThat(saved.getDescription()).contains("Error de cobro");
    }

    private Order buildOrder(UUID orderId) {
        Order order = new Order();
        order.setId(orderId);
        order.setStoreId(UUID.randomUUID());
        order.setOrderNumber("POS-20261202-ABC123");
        return order;
    }

    private OrderItem buildItem(UUID merchantId, String earning, String subtotal) {
        OrderItem item = new OrderItem();
        item.setMerchantId(merchantId);
        item.setMerchantEarningAmount(new BigDecimal(earning));
        item.setSubtotalAmount(new BigDecimal(subtotal));
        return item;
    }
}
