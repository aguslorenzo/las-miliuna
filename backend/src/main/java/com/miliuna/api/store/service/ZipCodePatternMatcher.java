package com.miliuna.api.store.service;

import com.miliuna.api.store.domain.ShippingZone;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Component
public class ZipCodePatternMatcher {

    public enum MatchSpecificity {
        NONE(0),
        WILDCARD(1),
        PREFIX(2),
        RANGE(3),
        EXACT(4);

        private final int rank;

        MatchSpecificity(int rank) {
            this.rank = rank;
        }

        public int getRank() {
            return rank;
        }
    }

    public record ZoneMatchResult(
            ShippingZone zone,
            MatchSpecificity specificity,
            int prefixLength,
            String matchedPattern
    ) {
    }

    public String normalizeZipDigits(String rawZipCode) {
        if (rawZipCode == null || rawZipCode.isBlank()) {
            throw new IllegalArgumentException("El código postal es obligatorio.");
        }
        String digits = rawZipCode.replaceAll("[^0-9]", "");
        if (digits.isEmpty() || digits.length() > 8) {
            throw new IllegalArgumentException("El código postal debe contener entre 1 y 8 dígitos numéricos.");
        }
        return digits;
    }

    public void validateZonePatterns(String rawPatterns) {
        if (rawPatterns == null || rawPatterns.isBlank()) {
            throw new IllegalArgumentException("Los patrones de código postal son obligatorios.");
        }
        String[] tokens = rawPatterns.split(",");
        int validTokens = 0;
        for (String rawToken : tokens) {
            String token = rawToken.trim();
            if (token.isEmpty()) {
                continue;
            }
            validateSingleToken(token);
            validTokens++;
        }
        if (validTokens == 0) {
            throw new IllegalArgumentException("Debe especificar al menos un patrón de código postal válido.");
        }
    }

    private void validateSingleToken(String token) {
        if ("*".equals(token)) {
            return;
        }
        if (token.matches("^\\d{1,8}$")) {
            return;
        }
        if (token.matches("^\\d{1,7}\\*$")) {
            return;
        }
        if (token.matches("^\\d{1,8}-\\d{1,8}$")) {
            String[] parts = token.split("-");
            long start = Long.parseLong(parts[0]);
            long end = Long.parseLong(parts[1]);
            if (start > end) {
                throw new IllegalArgumentException(
                        "El rango de código postal '" + token + "' es inválido: el inicio no puede ser mayor al fin."
                );
            }
            return;
        }
        throw new IllegalArgumentException(
                "El patrón de código postal '" + token + "' tiene un formato inválido. Use códigos exactos (5000), rangos (5000-5099), prefijos (50*) o comodín (*)."
        );
    }

    public Optional<ZoneMatchResult> findBestMatch(String rawZipCode, List<ShippingZone> activeZones) {
        String zipDigits = normalizeZipDigits(rawZipCode);
        if (activeZones == null || activeZones.isEmpty()) {
            return Optional.empty();
        }

        return activeZones.stream()
                .filter(ShippingZone::isActive)
                .map(zone -> evaluateZone(zipDigits, zone))
                .flatMap(Optional::stream)
                .max(Comparator
                        .comparingInt((ZoneMatchResult r) -> r.zone().getPriority())
                        .thenComparingInt(r -> r.specificity().getRank())
                        .thenComparingInt(ZoneMatchResult::prefixLength)
                        .thenComparing(r -> r.zone().getPrice(), Comparator.reverseOrder())
                );
    }

    public Optional<ZoneMatchResult> evaluateZone(String zipDigits, ShippingZone zone) {
        String patterns = zone.getZipCodePatterns();
        if (patterns == null || patterns.isBlank()) {
            return Optional.empty();
        }

        long zipValue = Long.parseLong(zipDigits);
        ZoneMatchResult bestInZone = null;

        for (String rawToken : patterns.split(",")) {
            String token = rawToken.trim();
            if (token.isEmpty()) {
                continue;
            }
            ZoneMatchResult candidate = matchSingleToken(zipDigits, zipValue, token, zone);
            if (candidate != null && isBetterZoneMatch(candidate, bestInZone)) {
                bestInZone = candidate;
            }
        }

        return Optional.ofNullable(bestInZone);
    }

    private ZoneMatchResult matchSingleToken(String zipDigits, long zipValue, String token, ShippingZone zone) {
        if ("*".equals(token)) {
            return new ZoneMatchResult(zone, MatchSpecificity.WILDCARD, 0, token);
        }
        if (token.matches("^\\d{1,8}$")) {
            long target = Long.parseLong(token);
            if (zipValue == target && zipDigits.equals(token)) {
                return new ZoneMatchResult(zone, MatchSpecificity.EXACT, token.length(), token);
            }
            return null;
        }
        if (token.matches("^\\d{1,8}-\\d{1,8}$")) {
            String[] parts = token.split("-");
            long start = Long.parseLong(parts[0]);
            long end = Long.parseLong(parts[1]);
            if (zipValue >= start && zipValue <= end) {
                return new ZoneMatchResult(zone, MatchSpecificity.RANGE, parts[0].length(), token);
            }
            return null;
        }
        if (token.matches("^\\d{1,7}\\*$")) {
            String prefix = token.substring(0, token.length() - 1);
            if (zipDigits.startsWith(prefix)) {
                return new ZoneMatchResult(zone, MatchSpecificity.PREFIX, prefix.length(), token);
            }
            return null;
        }
        return null;
    }

    private boolean isBetterZoneMatch(ZoneMatchResult candidate, ZoneMatchResult current) {
        if (current == null) {
            return true;
        }
        int rankDiff = Integer.compare(candidate.specificity().getRank(), current.specificity().getRank());
        if (rankDiff != 0) {
            return rankDiff > 0;
        }
        return candidate.prefixLength() > current.prefixLength();
    }
}
