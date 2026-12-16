package com.miliuna.api.common.seed;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.domain.UserRole;
import com.miliuna.api.store.domain.OperationalMode;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Component
@Order(1)
@ConditionalOnProperty(prefix = "app.seeder", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(SeederProperties.class)
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SeederProperties seederProperties;
    private final String defaultStoreSlug;
    private final String defaultStoreName;

    public DataSeeder(
            StoreRepository storeRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            SeederProperties seederProperties,
            @Value("${app.default-store-slug:las-mili-y-una}") String defaultStoreSlug,
            @Value("${app.default-store-name:Las Miliuna}") String defaultStoreName
    ) {
        this.storeRepository = storeRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.seederProperties = seederProperties;
        this.defaultStoreSlug = defaultStoreSlug;
        this.defaultStoreName = defaultStoreName;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedInitialData();
    }

    @Transactional
    public void seedInitialData() {
        Store store = storeRepository.findBySlug(defaultStoreSlug)
                .map(existingStore -> {
                    boolean changed = false;
                    if ("Las Mili y Una".equals(existingStore.getName())
                            && defaultStoreName != null && !defaultStoreName.isBlank()
                            && !defaultStoreName.equals(existingStore.getName())) {
                        existingStore.setName(defaultStoreName.trim());
                        changed = true;
                        log.info("DataSeeder: Updated legacy default store name to '{}' (slug={})",
                                existingStore.getName(), existingStore.getSlug());
                    }
                    String configuredPhone = seederProperties.getStoreWhatsappPhone();
                    if ((existingStore.getWhatsappPhone() == null || existingStore.getWhatsappPhone().isBlank())
                            && configuredPhone != null && !configuredPhone.isBlank()) {
                        existingStore.setWhatsappPhone(configuredPhone.trim());
                        changed = true;
                    }
                    return changed ? storeRepository.save(existingStore) : existingStore;
                })
                .orElseGet(() -> {
                    Store newStore = new Store();
                    newStore.setName(defaultStoreName);
                    newStore.setSlug(defaultStoreSlug);
                    newStore.setOperationalMode(OperationalMode.ONLINE_OPEN);
                    if (seederProperties.getStoreWhatsappPhone() != null && !seederProperties.getStoreWhatsappPhone().isBlank()) {
                        newStore.setWhatsappPhone(seederProperties.getStoreWhatsappPhone().trim());
                    }
                    newStore.setSettings(Map.of("currency", "ARS", "timezone", "America/Argentina/Buenos_Aires"));
                    Store saved = storeRepository.save(newStore);
                    log.info("DataSeeder: Created default store '{}' (slug={})", saved.getName(), saved.getSlug());
                    return saved;
                });

        String adminEmail = seederProperties.getAdminEmail().trim().toLowerCase();
        userRepository.findByEmailIgnoreCase(adminEmail)
                .ifPresentOrElse(
                        existingUser -> {
                            if (existingUser.getDefaultStoreId() == null) {
                                existingUser.setDefaultStoreId(store.getId());
                                userRepository.save(existingUser);
                            }
                        },
                        () -> {
                            User admin = new User();
                            admin.setEmail(adminEmail);
                            admin.setPasswordHash(passwordEncoder.encode(seederProperties.getAdminPassword()));
                            admin.setRole(UserRole.ADMIN);
                            admin.setDefaultStoreId(store.getId());
                            admin.setActive(true);
                            userRepository.save(admin);
                            log.info("DataSeeder: Created initial ADMIN user '{}'", adminEmail);
                        }
                );
    }
}
