package com.xd.kbgovernance.testutil;

import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.KbArticle;

import java.time.LocalDate;
import java.util.List;

/**
 * 测试夹具：构造样例条目与业务规则。
 */
public final class TestFixtures {

    private TestFixtures() {
    }

    public static KbArticle article(String id, String question, String answer, String category) {
        return new KbArticle(id, question, answer, category,
                LocalDate.of(2023, 6, 1), LocalDate.of(2023, 6, 1));
    }

    public static KbArticle article(String id, String question, String answer, String category,
                                    LocalDate updated) {
        return new KbArticle(id, question, answer, category,
                LocalDate.of(2023, 6, 1), updated);
    }

    /** 与 task6_business_context.md 一致的核心规则集 */
    public static List<BusinessRule> standardRules() {
        return List.of(
                new BusinessRule("退货政策", "普通商品：7 天无理由退货", false),
                new BusinessRule("退货政策", "质量问题：30 天内可退换", false),
                new BusinessRule("退货政策", "非质量问题退货运费：买家承担", false),
                new BusinessRule("退货政策", "质量问题退货运费：商家承担", false),
                new BusinessRule("发货与物流", "发货时间：下单后 24 小时内（预售商品除外）", false),
                new BusinessRule("发货与物流", "合作快递：中通、韵达、圆通（系统自动分配）", false),
                new BusinessRule("发货与物流", "到货时间：一般 3-5 天", false),
                new BusinessRule("支付", "支持：微信、支付宝、银行卡、花呗、信用卡", false),
                new BusinessRule("支付", "不支持：货到付款", true),
                new BusinessRule("发票", "支持电子发票（订单详情页申请）", false),
                new BusinessRule("发票", "不支持纸质发票", true),
                new BusinessRule("会员等级", "普通会员：注册即享", false),
                new BusinessRule("会员等级", "银卡会员：累计消费满 2000 元，享 95 折", false),
                new BusinessRule("会员等级", "金卡会员：累计消费满 8000 元，享 9 折 + 优先客服", false),
                new BusinessRule("优惠券", "当前活动：满 200 减 20、满 500 减 60", false),
                new BusinessRule("优惠券", "优惠券不叠加使用", true),
                new BusinessRule("客服渠道", "在线客服：9:00-22:00", false),
                new BusinessRule("客服渠道", "电话客服：9:00-18:00", false),
                new BusinessRule("客服渠道", "邮件客服：24 小时内回复", false));
    }
}
