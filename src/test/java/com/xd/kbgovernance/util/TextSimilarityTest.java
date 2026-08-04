package com.xd.kbgovernance.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TextSimilarityTest {

    @Test
    void identicalTextHasSimilarityOne() {
        assertThat(TextSimilarity.jaccard("退货政策是什么？", "退货政策是什么？"))
                .isCloseTo(1.0, within(1e-9));
    }

    @Test
    void unrelatedTextHasLowSimilarity() {
        assertThat(TextSimilarity.jaccard("退货政策是什么？", "怎么修改手机号？")).isLessThan(0.2);
    }

    @Test
    void blankTextReturnsZero() {
        assertThat(TextSimilarity.jaccard("", "任意文本")).isZero();
        assertThat(TextSimilarity.jaccard(null, "任意文本")).isZero();
    }

    @Test
    void normalizeRemovesPunctuationAndWhitespace() {
        assertThat(TextSimilarity.normalize("满 200 减 20、")).isEqualTo("满200减20");
    }
}
