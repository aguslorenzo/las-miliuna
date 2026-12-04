package com.miliuna.api.store.service;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.store.api.dto.StoreStatusResponse;
import com.miliuna.api.store.domain.OperationalMode;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StoreService {

    private final StoreRepository storeRepository;
    private final StoreContextResolver storeContextResolver;

    public StoreService(StoreRepository storeRepository, StoreContextResolver storeContextResolver) {
        this.storeRepository = storeRepository;
        this.storeContextResolver = storeContextResolver;
    }

    @Transactional(readOnly = true)
    public StoreStatusResponse getPublicStoreStatus(HttpServletRequest request) {
        Store store = storeContextResolver.resolvePublicStore(request);
        return toStatusResponse(store);
    }

    @Transactional
    public StoreStatusResponse updateOperationalMode(OperationalMode newMode) {
        Store store = storeContextResolver.resolveAdminStore();
        store.setOperationalMode(newMode);
        Store updated = storeRepository.saveAndFlush(store);
        return toStatusResponse(updated);
    }

    private StoreStatusResponse toStatusResponse(Store store) {
        boolean onlineOpen = store.getOperationalMode() == OperationalMode.ONLINE_OPEN;
        String message = onlineOpen
                ? "La tienda online se encuentra abierta para compras y reservas."
                : "La tienda online se encuentra pausada temporalmente mientras atendemos en el local físico.";
        return new StoreStatusResponse(
                store.getId(),
                store.getName(),
                store.getSlug(),
                store.getOperationalMode(),
                onlineOpen,
                message,
                store.getUpdatedAt()
        );
    }
}
