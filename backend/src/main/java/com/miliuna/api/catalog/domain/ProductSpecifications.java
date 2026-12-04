package com.miliuna.api.catalog.domain;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class ProductSpecifications {

    private ProductSpecifications() {
    }

    public static Specification<Product> forAdminFilter(
            UUID storeId,
            UUID merchantId,
            UUID categoryId,
            Boolean isActive,
            String q
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("storeId"), storeId));

            if (merchantId != null) {
                predicates.add(cb.equal(root.get("merchantId"), merchantId));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("categoryId"), categoryId));
            }
            if (isActive != null) {
                predicates.add(cb.equal(root.get("active"), isActive));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<Product> forPublicCatalog(
            UUID storeId,
            Collection<UUID> allowedActiveMerchantIds,
            UUID categoryId,
            String q,
            boolean onlyInStock
    ) {
        return (root, query, cb) -> {
            if (allowedActiveMerchantIds == null || allowedActiveMerchantIds.isEmpty()) {
                return cb.disjunction();
            }

            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("storeId"), storeId));
            predicates.add(cb.isTrue(root.get("active")));
            predicates.add(root.get("channelVisibility").in(List.of(ChannelVisibility.BOTH, ChannelVisibility.WEB_ONLY)));
            predicates.add(root.get("merchantId").in(allowedActiveMerchantIds));

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("categoryId"), categoryId));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern)
                ));
            }
            if (onlyInStock) {
                predicates.add(cb.greaterThan(root.get("stockAvailable"), 0));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<Product> forPosSearch(
            UUID storeId,
            String normalizedSku,
            String q,
            UUID merchantId
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("storeId"), storeId));
            predicates.add(cb.isTrue(root.get("active")));
            predicates.add(root.get("channelVisibility").in(List.of(ChannelVisibility.BOTH, ChannelVisibility.POS_ONLY)));

            if (merchantId != null) {
                predicates.add(cb.equal(root.get("merchantId"), merchantId));
            }
            if (normalizedSku != null && !normalizedSku.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("sku")), normalizedSku));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
