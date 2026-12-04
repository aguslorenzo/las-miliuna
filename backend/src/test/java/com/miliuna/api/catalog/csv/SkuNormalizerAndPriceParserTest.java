package com.miliuna.api.catalog.csv;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SkuNormalizerAndPriceParserTest {

    @Test
    void normalizePrefixStripsWhitespaceAndTrailingHyphensAndForcesUppercase() {
        assertThat(SkuNormalizer.normalizePrefix(" t3- ")).isEqualTo("T3");
        assertThat(SkuNormalizer.normalizePrefix("a12---")).isEqualTo("A12");
        assertThat(SkuNormalizer.normalizePrefix("MILI01")).isEqualTo("MILI01");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "---", "T3-A", "T_3", "ABCDEFGHIJKLMNOPQRSTU"})
    void normalizePrefixRejectsInvalidFormats(String invalidPrefix) {
        assertThatThrownBy(() -> SkuNormalizer.normalizePrefix(invalidPrefix))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void normalizeProductSkuIsIdempotentAndReplacesInternalSpacesWithHyphens() {
        assertThat(SkuNormalizer.normalizeProductSku("T3", "c1")).isEqualTo("T3-C1");
        assertThat(SkuNormalizer.normalizeProductSku("T3", " C1 ")).isEqualTo("T3-C1");
        assertThat(SkuNormalizer.normalizeProductSku("T3", "t3-c1")).isEqualTo("T3-C1");
        assertThat(SkuNormalizer.normalizeProductSku("T3", "T3-C1")).isEqualTo("T3-C1");
        assertThat(SkuNormalizer.normalizeProductSku("T3", "vela 01 grande")).isEqualTo("T3-VELA-01-GRANDE");
        assertThat(SkuNormalizer.normalizeProductSku(" t3- ", "t3-vela 01")).isEqualTo("T3-VELA-01");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "T3-"})
    void normalizeProductSkuRejectsBlankOrPrefixOnlyCode(String invalidCode) {
        assertThatThrownBy(() -> SkuNormalizer.normalizeProductSku("T3", invalidCode))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "$ 12.500       | 12500.00",
            "$12.500        | 12500.00",
            "1.250.000      | 1250000.00",
            "12.500,50      | 12500.50",
            "1.250.000,75   | 1250000.75",
            "12500,50       | 12500.50",
            "12500,5        | 12500.50",
            "12500.50       | 12500.50",
            "12500.5        | 12500.50",
            "12500          | 12500.00",
            "0              | 0.00",
            "ARS 8.900      | 8900.00"
    })
    void parseArgentinePriceNormalizesRegionalFormats(String rawPrice, String expectedDecimal) {
        BigDecimal parsed = ArgentinePriceParser.parse(rawPrice);
        assertThat(parsed).isEqualByComparingTo(new BigDecimal(expectedDecimal));
        assertThat(parsed.scale()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "abc",
            "-100",
            "$-12.500",
            "12,500.50",
            "12.50.00",
            "12,50,00",
            "12.5000"
    })
    void parseArgentinePriceRejectsNegativeOrMalformedInputs(String invalidPrice) {
        assertThatThrownBy(() -> ArgentinePriceParser.parse(invalidPrice))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
