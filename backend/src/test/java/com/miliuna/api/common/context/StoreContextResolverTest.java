package com.miliuna.api.common.context;

import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StoreContextResolverTest {

    private final StoreContextResolver resolver = new StoreContextResolver(
            Mockito.mock(StoreRepository.class),
            "las-mili-y-una"
    );

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldResolveAdminUserIdFromValidJwtSubject() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = new Jwt(
                "token-value",
                Instant.now(),
                Instant.now().plusSeconds(3600),
                Map.of("alg", "HS256"),
                Map.of("sub", userId.toString(), "store_id", UUID.randomUUID().toString())
        );
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        assertThat(resolver.resolveAdminUserId()).isEqualTo(userId);
    }

    @Test
    void shouldRejectMissingOrMalformedJwtSubject() {
        Jwt malformedJwt = new Jwt(
                "token-value",
                Instant.now(),
                Instant.now().plusSeconds(3600),
                Map.of("alg", "HS256"),
                Map.of("sub", "not-a-uuid", "store_id", UUID.randomUUID().toString())
        );
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(malformedJwt));

        assertThatThrownBy(resolver::resolveAdminUserId)
                .isInstanceOf(AccessDeniedException.class);

        SecurityContextHolder.clearContext();
        assertThatThrownBy(resolver::resolveAdminUserId)
                .isInstanceOf(AccessDeniedException.class);
    }
}
