package com.miliuna.api.order.job;

import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class OrderExpirationTxService {

    private static final Logger log = LoggerFactory.getLogger(OrderExpirationTxService.class);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;

    public OrderExpirationTxService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            ProductRepository productRepository
    ) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productRepository = productRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean expireOrderIsolated(UUID orderId) {
        Optional<Order> lockedOrderOpt = orderRepository.lockPendingOrderSkipLocked(orderId);
        if (lockedOrderOpt.isEmpty()) {
            return false;
        }

        Order order = lockedOrderOpt.get();
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            return false;
        }

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        Map<UUID, Integer> quantitiesByProduct = new TreeMap<>();
        for (OrderItem item : items) {
            quantitiesByProduct.merge(item.getProductId(), item.getQuantity(), Integer::sum);
        }

        if (!quantitiesByProduct.isEmpty()) {
            List<Product> lockedProducts = productRepository.findAllByStoreIdAndIdInOrderByIdAscForUpdate(
                    order.getStoreId(),
                    quantitiesByProduct.keySet()
            );
            for (Product product : lockedProducts) {
                int qty = quantitiesByProduct.getOrDefault(product.getId(), 0);
                int releaseQty = Math.min(product.getStockReserved(), qty);
                product.setStockReserved(product.getStockReserved() - releaseQty);
                product.setStockAvailable(product.getStockAvailable() + releaseQty);
            }
            productRepository.saveAllAndFlush(lockedProducts);
        }

        order.setStatus(OrderStatus.EXPIRED);
        String existingNotes = order.getNotes();
        String expiredNote = "Reserva temporal expirada automáticamente por vencimiento de TTL.";
        order.setNotes((existingNotes == null || existingNotes.isBlank()) ? expiredNote : existingNotes + " | " + expiredNote);
        orderRepository.saveAndFlush(order);

        log.info("OrderExpirationJob: Expired order {} (id={}) and released reserved stock.",
                order.getOrderNumber(), order.getId());
        return true;
    }
}
