package com.miliuna.api.store.service;

import com.miliuna.api.store.domain.ShippingZone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZipCodePatternMatcherTest {

    private ZipCodePatternMatcher matcher;

    @BeforeEach
    void setUp() {
        matcher = new ZipCodePatternMatcher();
    }

    @Test
    void shouldNormalizeAlphanumericArgentineCPAIntoDigits() {
        assertThat(matcher.normalizeZipDigits("X5000ABC")).isEqualTo("5000");
        assertThat(matcher.normalizeZipDigits(" 1425 ")).isEqualTo("1425");
    }

    @Test
    void shouldRejectBlankOrInvalidZipCode() {
        assertThatThrownBy(() -> matcher.normalizeZipDigits("   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("obligatorio");

        assertThatThrownBy(() -> matcher.normalizeZipDigits("ABCD"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dígitos");
    }

    @Test
    void shouldSelectBestMatchingZoneByPriorityAndSpecificity() {
        ShippingZone nationwide = buildZone("Resto del País", "*", new BigDecimal("8500.00"), 10);
        ShippingZone cordobaProvince = buildZone("Interior Córdoba", "51*, 52*, 58*", new BigDecimal("6000.00"), 50);
        ShippingZone cordobaCapital = buildZone("Córdoba Capital", "5000-5099, 5105", new BigDecimal("4500.00"), 100);
        ShippingZone villaAllendeExact = buildZone("Villa Allende Promo", "5105", new BigDecimal("3500.00"), 100);

        List<ShippingZone> zones = List.of(nationwide, cordobaProvince, cordobaCapital, villaAllendeExact);

        Optional<ZipCodePatternMatcher.ZoneMatchResult> match5000 = matcher.findBestMatch("5000", zones);
        assertThat(match5000).isPresent();
        assertThat(match5000.get().zone().getName()).isEqualTo("Córdoba Capital");
        assertThat(match5000.get().specificity()).isEqualTo(ZipCodePatternMatcher.MatchSpecificity.RANGE);

        // Same priority (100), but EXACT ("5105") beats RANGE/LIST when comparing specificity
        ShippingZone cordobaRange5100 = buildZone("Gran Córdoba Rango", "5100-5199", new BigDecimal("5000.00"), 100);
        Optional<ZipCodePatternMatcher.ZoneMatchResult> match5105 =
                matcher.findBestMatch("5105", List.of(cordobaRange5100, villaAllendeExact));
        assertThat(match5105).isPresent();
        assertThat(match5105.get().zone().getName()).isEqualTo("Villa Allende Promo");
        assertThat(match5105.get().specificity()).isEqualTo(ZipCodePatternMatcher.MatchSpecificity.EXACT);

        // Prefix match
        Optional<ZipCodePatternMatcher.ZoneMatchResult> match5152 = matcher.findBestMatch("5152", zones);
        assertThat(match5152).isPresent();
        assertThat(match5152.get().zone().getName()).isEqualTo("Interior Córdoba");

        // Wildcard fallback
        Optional<ZipCodePatternMatcher.ZoneMatchResult> match9410 = matcher.findBestMatch("9410", zones);
        assertThat(match9410).isPresent();
        assertThat(match9410.get().zone().getName()).isEqualTo("Resto del País");
    }

    @Test
    void shouldReturnEmptyWhenNoActiveZoneMatches() {
        ShippingZone cordobaOnly = buildZone("Córdoba Capital", "5000-5099", new BigDecimal("4500.00"), 100);
        assertThat(matcher.findBestMatch("9410", List.of(cordobaOnly))).isEmpty();
    }

    @Test
    void shouldValidateZonePatternsSyntaxAndRejectInvalidRanges() {
        matcher.validateZonePatterns("5000, 5001-5099, 51*, *");

        assertThatThrownBy(() -> matcher.validateZonePatterns("5099-5000"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("inicio no puede ser mayor al fin");

        assertThatThrownBy(() -> matcher.validateZonePatterns("INVALID-PATTERN"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("formato inválido");
    }

    private ShippingZone buildZone(String name, String patterns, BigDecimal price, int priority) {
        ShippingZone zone = new ShippingZone();
        zone.setId(UUID.randomUUID());
        zone.setStoreId(UUID.randomUUID());
        zone.setName(name);
        zone.setZipCodePatterns(patterns);
        zone.setPrice(price);
        zone.setPriority(priority);
        zone.setActive(true);
        return zone;
    }
}
