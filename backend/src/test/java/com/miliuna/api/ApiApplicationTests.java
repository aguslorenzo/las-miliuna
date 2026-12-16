package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.domain.UserRole;
import com.miliuna.api.common.seed.DataSeeder;
import com.miliuna.api.store.domain.OperationalMode;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApiApplicationTests extends AbstractIntegrationTest {

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DataSeeder dataSeeder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoadsAndFlywayV1IndexesAndSeederAreIdempotent() {
        Store defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        assertThat(defaultStore.getName()).isEqualTo("Las Miliuna");
        assertThat(defaultStore.getOperationalMode()).isEqualTo(OperationalMode.ONLINE_OPEN);

        User adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        assertThat(adminUser.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(adminUser.isActive()).isTrue();
        assertThat(adminUser.getDefaultStoreId()).isEqualTo(defaultStore.getId());

        // Verify idempotency on second run
        long storesBefore = storeRepository.count();
        long usersBefore = userRepository.count();
        dataSeeder.seedInitialData();
        assertThat(storeRepository.count()).isEqualTo(storesBefore);
        assertThat(userRepository.count()).isEqualTo(usersBefore);

        // Verify multi-tenant composite indexes and partial index in PostgreSQL catalog
        List<String> indexNames = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public'",
                String.class
        );
        assertThat(indexNames).contains(
                "idx_products_store_catalog",
                "idx_products_store_merchant",
                "idx_orders_store_status_created",
                "idx_orders_pending_expiration",
                "idx_order_items_order",
                "idx_order_items_merchant",
                "idx_ledger_store_merchant_created",
                "idx_shipping_zones_store_active"
        );
    }

    @Test
    void dataSeederUpdatesLegacyStoreNameWithoutTouchingCustomName() {
        Store store = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        try {
            // 1. Legacy name "Las Mili y Una" gets updated to "Las Miliuna" while preserving slug
            store.setName("Las Mili y Una");
            storeRepository.saveAndFlush(store);

            dataSeeder.seedInitialData();

            Store updated = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
            assertThat(updated.getName()).isEqualTo("Las Miliuna");
            assertThat(updated.getSlug()).isEqualTo("las-mili-y-una");

            // 2. Custom store name is preserved untouched
            updated.setName("Mi Tienda Personalizada");
            storeRepository.saveAndFlush(updated);

            dataSeeder.seedInitialData();

            Store preserved = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
            assertThat(preserved.getName()).isEqualTo("Mi Tienda Personalizada");
        } finally {
            Store restore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
            restore.setName("Las Miliuna");
            storeRepository.saveAndFlush(restore);
        }
    }
}
