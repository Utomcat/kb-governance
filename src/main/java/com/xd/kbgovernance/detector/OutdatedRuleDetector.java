package com.xd.kbgovernance.detector;

import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.KbArticle;
import com.xd.kbgovernance.util.FactExtractor;
import com.xd.kbgovernance.util.TextSimilarity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 内容过时检测器：将条目答案与业务规则事实表逐项比对（规则引擎）。
 * <p>
 * 覆盖的检查维度：
 * <ol>
 *   <li>发货时效（小时数）</li>
 *   <li>快递公司名称（是否出现合作快递之外的公司）</li>
 *   <li>否定性规则（货到付款、纸质发票、优惠券叠加）</li>
 *   <li>会员门槛金额与折扣</li>
 *   <li>优惠券面额（满X减Y）</li>
 *   <li>在线客服时间（7x24 vs 具体时段）</li>
 *   <li>无理由退货天数</li>
 *   <li>退货运费承担方</li>
 * </ol>
 */
@Component
public final class OutdatedRuleDetector implements IssueDetector {

    private static final Pattern NO_REASON = Pattern.compile("(\\d+)\\s*天无理由");
    private static final Pattern SHIP_HOURS = Pattern.compile("(\\d+)\\s*小时内发货");
    private static final Pattern SHIP_HOURS_ANY = Pattern.compile("(\\d+)\\s*小时内");
    private static final Pattern CS_TIME_RANGE = Pattern.compile("(\\d{1,2}:\\d{2})\\s*[-~～]\\s*(\\d{1,2}:\\d{2})");

    @Override
    public List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules) {
        RuleFacts facts = RuleFacts.from(rules);
        List<Issue> issues = new ArrayList<>();
        for (KbArticle article : articles) {
            if (article.answerBlank()) {
                continue;
            }
            checkShipHours(article, facts, issues);
            checkCouriers(article, facts, issues);
            checkNegativeRules(article, facts, issues);
            checkMemberFacts(article, facts, issues);
            checkCouponAmounts(article, facts, issues);
            checkCsHours(article, facts, issues);
            checkNoReasonDays(article, facts, issues);
            checkReturnFreight(article, facts, issues);
        }
        return issues;
    }

    /** 发货时效：答案中的"X小时内发货"与规则不符（答案同时提到规则值时视为有豁免说明，不判过时） */
    private void checkShipHours(KbArticle article, RuleFacts facts, List<Issue> issues) {
        if (facts.shipHours <= 0 || !article.question().contains("发货")) {
            return;
        }
        Matcher m = SHIP_HOURS.matcher(article.answer());
        if (m.find()) {
            int hours = Integer.parseInt(m.group(1));
            if (hours != facts.shipHours && !article.answer().contains(facts.shipHours + "小时")) {
                issues.add(Issue.of(article.id(), article.question(), IssueType.OUTDATED,
                        String.format("【发货时效过时】答案称 %d 小时内发货，当前规则为下单后 %d 小时内发货（预售除外）",
                                hours, facts.shipHours),
                        ruleEvidence(facts.shipRule), null));
            }
        }
    }

    /** 快递公司：答案出现合作快递名单之外的公司 */
    private void checkCouriers(KbArticle article, RuleFacts facts, List<Issue> issues) {
        if (facts.allowedCouriers.isEmpty()) {
            return;
        }
        List<String> mentioned = FactExtractor.extractCouriers(article.answer());
        List<String> illegal = mentioned.stream()
                .filter(c -> !facts.allowedCouriers.contains(c))
                .toList();
        if (!illegal.isEmpty()) {
            issues.add(Issue.of(article.id(), article.question(), IssueType.OUTDATED,
                    String.format("【快递公司错误】答案提到 %s，当前合作快递为 %s（系统自动分配）",
                            String.join("、", illegal), String.join("、", facts.allowedCouriers)),
                    ruleEvidence(facts.courierRule), null));
        }
    }

    /** 否定性规则：答案肯定了规则明确禁止的事项（货到付款/纸质发票/优惠券叠加） */
    private void checkNegativeRules(KbArticle article, RuleFacts facts, List<Issue> issues) {
        for (NegativeItem item : facts.negativeItems) {
            String text = article.answer();
            if (!text.contains(item.item)) {
                continue;
            }
            boolean denied = text.contains("不支持" + item.item) || text.contains(item.item + "不");
            boolean affirmed = text.contains("支持" + item.item)
                    || text.contains("可以")
                    || text.contains("一起寄出")
                    || text.contains("支持")
                    || ("叠加".equals(item.item) && text.contains("最多叠加"));
            if (affirmed && !denied) {
                issues.add(Issue.of(article.id(), article.question(), IssueType.OUTDATED,
                        String.format("【违反业务规则】答案肯定 \"%s\"，当前规则明确：%s", item.item, item.ruleFact),
                        ruleEvidence(item.ruleFact), null));
            }
        }
    }

    /** 会员门槛与折扣：答案中的满X元/X折与规则集合不一致 */
    private void checkMemberFacts(KbArticle article, RuleFacts facts, List<Issue> issues) {
        if (facts.memberFacts.isEmpty() || !"会员".equals(article.category())) {
            return;
        }
        List<String> answerFacts = FactExtractor.extractMemberFacts(article.answer());
        if (answerFacts.isEmpty()) {
            return;
        }
        boolean mismatch = answerFacts.stream().anyMatch(f -> !facts.memberFacts.contains(f));
        if (mismatch) {
            issues.add(Issue.of(article.id(), article.question(), IssueType.OUTDATED,
                    String.format("【会员政策过时】答案称 %s，当前规则为 %s",
                            String.join("、", answerFacts), String.join("、", facts.memberFacts)),
                    ruleEvidence(facts.memberRule), null));
        }
    }

    /** 优惠券面额：答案中的满X减Y与规则不一致 */
    private void checkCouponAmounts(KbArticle article, RuleFacts facts, List<Issue> issues) {
        if (facts.couponPairs.isEmpty()) {
            return;
        }
        List<String> answerPairs = FactExtractor.extractFullReductions(article.answer());
        if (answerPairs.isEmpty()) {
            return;
        }
        boolean mismatch = answerPairs.stream().anyMatch(p -> !facts.couponPairs.contains(p));
        if (mismatch) {
            issues.add(Issue.of(article.id(), article.question(), IssueType.OUTDATED,
                    String.format("【优惠券活动过时】答案称 %s，当前活动为 %s",
                            String.join("、", answerPairs), String.join("、", facts.couponPairs)),
                    ruleEvidence(facts.couponRule), null));
        }
    }

    /** 客服时间：答案称 7x24/全天候，但规则为具体时段 */
    private void checkCsHours(KbArticle article, RuleFacts facts, List<Issue> issues) {
        if (facts.onlineCsTimeRange.isEmpty() || !article.question().contains("在线客服")) {
            return;
        }
        String answer = article.answer();
        if (answer.contains("7x24") || answer.contains("7×24") || answer.contains("全天候")) {
            issues.add(Issue.of(article.id(), article.question(), IssueType.OUTDATED,
                    String.format("【客服时间过时】答案称全天候服务，当前在线客服时间为 %s", facts.onlineCsTimeRange),
                    ruleEvidence(facts.csRule), null));
        }
    }

    /** 无理由退货天数：答案中的"X天无理由"与规则不符 */
    private void checkNoReasonDays(KbArticle article, RuleFacts facts, List<Issue> issues) {
        if (facts.noReasonDays <= 0) {
            return;
        }
        Matcher m = NO_REASON.matcher(article.answer());
        if (m.find()) {
            int days = Integer.parseInt(m.group(1));
            if (days != facts.noReasonDays) {
                issues.add(Issue.of(article.id(), article.question(), IssueType.OUTDATED,
                        String.format("【退货政策过时】答案称 %d 天无理由退货，当前规则为 %d 天无理由退货",
                                days, facts.noReasonDays),
                        ruleEvidence(facts.returnRule), null));
            }
        }
    }

    /** 退货运费承担：答案称"所有退货运费商家承担"，与"非质量问题买家承担"矛盾 */
    private void checkReturnFreight(KbArticle article, RuleFacts facts, List<Issue> issues) {
        if (!facts.hasFreightRule) {
            return;
        }
        String answer = article.answer();
        if (answer.contains("所有退货") && answer.contains("商家承担")) {
            issues.add(Issue.of(article.id(), article.question(), IssueType.OUTDATED,
                    "【退货运费规则过时】答案称所有退货运费均由商家承担，当前规则为：非质量问题退货运费买家承担，质量问题商家承担",
                    ruleEvidence(facts.freightRule), null));
        }
    }

    private String ruleEvidence(String fact) {
        return fact == null ? "" : "业务规则原文：\"" + fact + "\"";
    }

    /** 从业务规则列表中提取的事实表 */
    static class RuleFacts {
        int shipHours = -1;
        String shipRule;
        List<String> allowedCouriers = List.of();
        String courierRule;
        List<NegativeItem> negativeItems = new ArrayList<>();
        List<String> memberFacts = new ArrayList<>();
        String memberRule;
        List<String> couponPairs = new ArrayList<>();
        String couponRule;
        String onlineCsTimeRange = "";
        String csRule;
        int noReasonDays = -1;
        String returnRule;
        boolean hasFreightRule;
        String freightRule;

        static RuleFacts from(List<BusinessRule> rules) {
            RuleFacts facts = new RuleFacts();
            for (BusinessRule rule : rules) {
                String fact = TextSimilarity.normalize(rule.fact());
                String raw = rule.fact();
                Matcher m;
                if (rule.topic().contains("发货") || rule.topic().contains("物流")) {
                    m = SHIP_HOURS_ANY.matcher(fact);
                    if (fact.contains("发货") && m.find() && facts.shipHours < 0) {
                        facts.shipHours = Integer.parseInt(m.group(1));
                        facts.shipRule = raw;
                    }
                    if (fact.contains("合作快递") || fact.contains("快递")) {
                        List<String> couriers = FactExtractor.extractCouriers(fact);
                        if (!couriers.isEmpty()) {
                            facts.allowedCouriers = couriers;
                            facts.courierRule = raw;
                        }
                    }
                }
                if (rule.topic().contains("客服")) {
                    // 时间段匹配必须用原文（normalize 会去掉冒号）
                    m = CS_TIME_RANGE.matcher(raw);
                    if (raw.contains("在线客服") && m.find()) {
                        facts.onlineCsTimeRange = m.group(1) + "-" + m.group(2);
                        facts.csRule = raw;
                    }
                }
                if (rule.topic().contains("会员")) {
                    facts.memberFacts.addAll(FactExtractor.extractMemberFacts(fact));
                    facts.memberRule = facts.memberRule == null ? raw : facts.memberRule + "；" + raw;
                }
                if (rule.topic().contains("优惠券")) {
                    facts.couponPairs.addAll(FactExtractor.extractFullReductions(fact));
                    facts.couponRule = facts.couponRule == null ? raw : facts.couponRule + "；" + raw;
                }
                if (rule.topic().contains("退货")) {
                    m = NO_REASON.matcher(fact);
                    if (m.find() && facts.noReasonDays < 0) {
                        facts.noReasonDays = Integer.parseInt(m.group(1));
                        facts.returnRule = raw;
                    }
                    if (fact.contains("运费")) {
                        facts.hasFreightRule = true;
                        facts.freightRule = facts.freightRule == null ? raw : facts.freightRule + "；" + raw;
                    }
                }
                if (rule.negative()) {
                    String item = extractNegativeItem(fact);
                    if (item != null) {
                        facts.negativeItems.add(new NegativeItem(item, raw));
                    }
                }
            }
            return facts;
        }

        /** 从否定规则中提取被禁止的事项，如 "不支持：货到付款" -> "货到付款" */
        private static String extractNegativeItem(String fact) {
            if (fact.contains("货到付款")) {
                return "货到付款";
            }
            if (fact.contains("纸质发票")) {
                return "纸质发票";
            }
            if (fact.contains("叠加")) {
                return "叠加";
            }
            return null;
        }
    }

    record NegativeItem(String item, String ruleFact) {
    }

    @Override
    public String name() {
        return "OutdatedRuleDetector（过时检测）";
    }
}
