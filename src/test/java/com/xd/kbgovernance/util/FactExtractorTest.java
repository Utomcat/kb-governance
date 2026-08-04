package com.xd.kbgovernance.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FactExtractorTest {

    @Test
    void extractsNoReasonDays() {
        Map<String, String> claims = FactExtractor.extractClaims("支持30天无理由退货，所有退货运费商家承担。");
        assertThat(claims.get(FactExtractor.KEY_NO_REASON_DAYS)).isEqualTo("30天");
        assertThat(claims.get(FactExtractor.KEY_RETURN_FREIGHT)).isEqualTo("所有退货运费商家承担");
    }

    @Test
    void extractsShipAndArrival() {
        Map<String, String> claims = FactExtractor.extractClaims("下单后48小时内发货，大部分地区2-3天到货。");
        assertThat(claims.get(FactExtractor.KEY_SHIP_HOURS)).isEqualTo("48小时内发货");
        assertThat(claims.get(FactExtractor.KEY_ARRIVAL_DAYS)).isEqualTo("2-3天到货");
    }

    @Test
    void extractsCodSupport() {
        Map<String, String> claims = FactExtractor.extractClaims("支持的，我们支持货到付款。");
        assertThat(claims.get(FactExtractor.KEY_COD)).isEqualTo("支持货到付款");
    }

    @Test
    void extractsCouriers() {
        assertThat(FactExtractor.extractCouriers("我们使用顺丰快递发货")).containsExactly("顺丰");
        assertThat(FactExtractor.extractCouriers("合作快递为中通、韵达")).containsExactly("中通", "韵达");
    }

    @Test
    void extractsFullReductions() {
        assertThat(FactExtractor.extractFullReductions("满 300 减 50 和满 600 减 120"))
                .containsExactly("满300减50", "满600减120");
    }

    @Test
    void extractsMemberFacts() {
        assertThat(FactExtractor.extractMemberFacts("满1000元享9折，满5000元享85折"))
                .containsExactly("满1000元", "满5000元", "9折", "85折");
    }
}
