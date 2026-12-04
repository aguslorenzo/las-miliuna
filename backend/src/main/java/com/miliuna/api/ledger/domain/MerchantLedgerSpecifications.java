package com.miliuna.api.ledger.domain;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class MerchantLedgerSpecifications {

    private MerchantLedgerSpecifications() {
    }

    public static Specification<MerchantLedgerEntry> forMerchantStatement(
            UUID storeId,
            UUID merchantId,
            LedgerEntryType entryType,
            Instant fromInclusive,
            Instant toExclusive
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("storeId"), storeId));
            predicates.add(cb.equal(root.get("merchantId"), merchantId));

            if (entryType != null) {
                predicates.add(cb.equal(root.get("entryType"), entryType));
            }
            if (fromInclusive != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromInclusive));
            }
            if (toExclusive != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), toExclusive));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
