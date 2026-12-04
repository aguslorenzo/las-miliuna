package com.miliuna.api.common.context;

import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class StoreContextResolver {

    public static final String STORE_SLUG_HEADER = "X-Store-Slug";
    public static final String STORE_ID_CLAIM = "store_id";

    private final StoreRepository storeRepository;
    private final String defaultStoreSlug;

    public StoreContextResolver(
            StoreRepository storeRepository,
            @Value("${app.default-store-slug:las-mili-y-una}") String defaultStoreSlug
    ) {
        this.storeRepository = storeRepository;
        this.defaultStoreSlug = defaultStoreSlug;
    }

    public Store resolvePublicStore(HttpServletRequest request) {
        String headerSlug = request != null ? request.getHeader(STORE_SLUG_HEADER) : null;
        String effectiveSlug = (headerSlug != null && !headerSlug.isBlank())
                ? headerSlug.trim()
                : defaultStoreSlug;

        return storeRepository.findBySlug(effectiveSlug)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la tienda con identificador: " + effectiveSlug
                ));
    }

    public UUID resolvePublicStoreId(HttpServletRequest request) {
        return resolvePublicStore(request).getId();
    }

    public UUID resolveAdminStoreId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new AccessDeniedException("No se encontró un token JWT válido en el contexto de seguridad.");
        }

        String storeIdClaim = jwt.getClaimAsString(STORE_ID_CLAIM);
        if (storeIdClaim == null || storeIdClaim.isBlank()) {
            throw new AccessDeniedException("El token JWT no contiene el claim store_id requerido.");
        }

        try {
            return UUID.fromString(storeIdClaim);
        } catch (IllegalArgumentException ex) {
            throw new AccessDeniedException("El claim store_id del token JWT tiene un formato inválido.");
        }
    }

    public Store resolveAdminStore() {
        UUID storeId = resolveAdminStoreId();
        return storeRepository.findById(storeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la tienda asociada al usuario autenticado."
                ));
    }

    public UUID resolveAdminUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new AccessDeniedException("No se encontró un token JWT válido en el contexto de seguridad.");
        }

        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new AccessDeniedException("El token JWT no contiene el identificador de usuario (sub) requerido.");
        }

        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            throw new AccessDeniedException("El identificador de usuario (sub) del token JWT tiene un formato inválido.");
        }
    }
}
