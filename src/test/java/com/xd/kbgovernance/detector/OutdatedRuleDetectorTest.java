package com.xd.kbgovernance.detector;

import com.xd.kbgovernance.model.Issue;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.xd.kbgovernance.testutil.TestFixtures.article;
import static com.xd.kbgovernance.testutil.TestFixtures.standardRules;
import static org.assertj.core.api.Assertions.assertThat;

class OutdatedRuleDetectorTest {

    private final OutdatedRuleDetector detector = new OutdatedRuleDetector();

    @Test
    void flagsWrongShipHours() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "多久能发货？", "下单后48小时内发货，请耐心等待。", "物流")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("发货时效过时");
    }

    @Test
    void ignoresCorrectShipHours() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "多久能发货？", "下单后24小时内发货（预售商品除外）。", "物流")), standardRules());
        assertThat(issues).isEmpty();
    }

    @Test
    void flagsIllegalCourier() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "用什么快递发货？", "我们默认使用顺丰快递发货。", "物流")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("快递公司错误").contains("顺丰");
    }

    @Test
    void flagsAffirmedNegativeRule() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "支持货到付款吗？", "支持的，我们支持货到付款。", "支付")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("货到付款");

        // 否定表述不应判过时
        List<Issue> denied = detector.detect(
                List.of(article("K01", "支持货到付款吗？", "抱歉，目前不支持货到付款。", "支付")), standardRules());
        assertThat(denied).isEmpty();
    }

    @Test
    void flagsPaperInvoiceAffirmation() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "怎么开发票？", "我们支持电子发票和纸质发票，下单时备注即可。", "发票")),
                standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("纸质发票");
    }

    @Test
    void flagsOutdatedMemberPolicy() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "会员有什么优惠？", "累计消费满1000元即可享受9折优惠。", "会员")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("会员政策过时");
    }

    @Test
    void flagsOutdatedCouponAmount() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "优惠券有哪些？", "当前有满300减50的优惠券可以领取。", "优惠券")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("优惠券活动过时");
    }

    @Test
    void flagsAllDayCsHours() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "在线客服时间是？", "在线客服提供7x24小时全天候服务。", "客服")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("客服时间过时").contains("9:00-22:00");
    }

    @Test
    void flagsWrongNoReasonDays() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "可以无理由退货吗？", "支持30天无理由退货，请放心购买。", "退换货")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("退货政策过时");
    }

    @Test
    void flagsWrongReturnFreight() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "退货运费谁出？", "所有退货运费均由商家承担，无需担心。", "退换货")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("退货运费规则过时");
    }

    @Test
    void skipsBlankAnswer() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "多久能发货？", "", "物流")), standardRules());
        assertThat(issues).isEmpty();
    }
}
