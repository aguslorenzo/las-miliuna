package com.miliuna.api.auth.service;

import com.miliuna.api.auth.api.dto.CurrentUserResponse;
import com.miliuna.api.auth.api.dto.LoginRequest;
import com.miliuna.api.auth.api.dto.LoginResponse;
import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String defaultStoreSlug;

    public AuthService(
            UserRepository userRepository,
            StoreRepository storeRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Value("${app.default-store-slug:las-mili-y-una}") String defaultStoreSlug
    ) {
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.defaultStoreSlug = defaultStoreSlug;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Credenciales inválidas"));

        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Credenciales inválidas");
        }

        UUID storeId = resolveUserStoreId(user);
        String token = jwtService.generateToken(user, storeId);

        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                user.getId(),
                user.getEmail(),
                user.getRole().name(),
                storeId
        );
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse getCurrentUser(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new BadCredentialsException("Token de autenticación inválido");
        }

        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ex) {
            throw new BadCredentialsException("Token de autenticación inválido");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadCredentialsException("El usuario autenticado ya no existe o fue desactivado"));

        if (!user.isActive()) {
            throw new BadCredentialsException("La cuenta de usuario se encuentra desactivada");
        }

        UUID storeId;
        String storeIdClaim = jwt.getClaimAsString(StoreContextResolver.STORE_ID_CLAIM);
        if (storeIdClaim != null && !storeIdClaim.isBlank()) {
            try {
                storeId = UUID.fromString(storeIdClaim);
            } catch (IllegalArgumentException ex) {
                throw new BadCredentialsException("El claim store_id del token es inválido");
            }
        } else {
            storeId = resolveUserStoreId(user);
        }

        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la tienda asociada a la sesión actual"
                ));

        return new CurrentUserResponse(
                user.getId(),
                user.getEmail(),
                user.getRole().name(),
                store.getId(),
                store.getName(),
                store.getSlug(),
                store.getOperationalMode().name()
        );
    }

    private UUID resolveUserStoreId(User user) {
        if (user.getDefaultStoreId() != null) {
            return user.getDefaultStoreId();
        }
        return storeRepository.findBySlug(defaultStoreSlug)
                .map(Store::getId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la tienda por defecto configurada: " + defaultStoreSlug
                ));
    }
}
