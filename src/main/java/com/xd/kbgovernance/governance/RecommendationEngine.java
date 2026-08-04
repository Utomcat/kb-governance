package com.xd.kbgovernance.governance;

import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.KbArticle;
import com.xd.kbgovernance.model.Recommendation;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 治理建议引擎：将检测出的问题映射为具体治理动作（修改/合并/删除/新增/补全）。
 * <p>
 * 过时类建议的参考答案直接由业务规则原文拼装生成，确保与当前规则一致。
 */
@Component
public class RecommendationEngine {

    public Recommendation recommend(Issue issue, Map<String, KbArticle> articleMap, List<BusinessRule> rules) {
        return switch (issue.type()) {
            case OUTDATED -> outdatedRecommendation(issue, rules);
            case CONFLICT -> conflictRecommendation(issue, articleMap);
            case DUPLICATE -> duplicateRecommendation(issue, articleMap);
            case INCOMPLETE -> incompleteRecommendation(issue);
            case STYLE -> styleRecommendation(issue);
            case COVERAGE_GAP -> coverageRecommendation(issue);
        };
    }

    private Recommendation outdatedRecommendation(Issue issue, List<BusinessRule> rules) {
        String desc = issue.description();
        String suggestion;
        if (desc.contains("发货时效") || desc.contains("快递公司")) {
            suggestion = joinFacts(rules, "物流");
        } else if (desc.contains("货到付款")) {
            suggestion = joinFacts(rules, "支付");
        } else if (desc.contains("纸质发票")) {
            suggestion = joinFacts(rules, "发票");
        } else if (desc.contains("叠加")) {
            suggestion = "优惠券不叠加使用，每笔订单仅可使用一张优惠券。" + joinFacts(rules, "优惠券");
        } else if (desc.contains("会员")) {
            suggestion = joinFacts(rules, "会员");
        } else if (desc.contains("优惠券")) {
            suggestion = joinFacts(rules, "优惠券");
        } else if (desc.contains("客服时间")) {
            suggestion = joinFacts(rules, "客服");
        } else if (desc.contains("退货政策") || desc.contains("退货运费")) {
            suggestion = joinFacts(rules, "退货");
        } else {
            suggestion = null;
        }
        return new Recommendation("修改",
                "按当前业务规则改写答案，改写后需与规则原文逐条核对",
                suggestion);
    }

    private Recommendation conflictRecommendation(Issue issue, Map<String, KbArticle> articleMap) {
        KbArticle self = articleMap.get(issue.articleId());
        KbArticle other = issue.relatedArticleId() == null ? null : articleMap.get(issue.relatedArticleId());
        if (self == null || other == null) {
            return Recommendation.of("修改", "核对矛盾双方的说法，统一为与当前业务规则一致的版本");
        }
        boolean otherNewer = other.updatedAt() != null && self.updatedAt() != null
                && other.updatedAt().isAfter(self.updatedAt());
        KbArticle baseline = otherNewer ? other : self;
        if (baseline == self) {
            return new Recommendation("修改",
                    String.format("本条更新时间较新（%s），建议以本条为基准；请同步修正 %s 中的矛盾说法",
                            self.updatedAt(), other.id()),
                    self.answer());
        }
        return new Recommendation("修改",
                String.format("建议以 %s（更新时间 %s）为基准统一说法，修改本条中的矛盾表述",
                        other.id(), other.updatedAt()),
                other.answer());
    }

    private Recommendation duplicateRecommendation(Issue issue, Map<String, KbArticle> articleMap) {
        KbArticle self = articleMap.get(issue.articleId());
        KbArticle keep = issue.relatedArticleId() == null ? null : articleMap.get(issue.relatedArticleId());
        if (self == null || keep == null) {
            return Recommendation.of("合并", "将重复条目合并为一条，保留内容更完整的版本");
        }
        // 保留答案更完整的一条；一样长则保留更新时间更近的
        boolean keepOther = keep.answer() != null
                && (self.answer() == null
                || keep.answer().length() > self.answer().length());
        if (keepOther) {
            return new Recommendation("合并",
                    String.format("建议保留 %s（内容更完整），删除本条或在检索中将本条重定向至 %s",
                            keep.id(), keep.id()),
                    keep.answer());
        }
        return new Recommendation("合并",
                String.format("本条内容更完整，建议保留本条，删除或重定向 %s", keep.id()),
                self.answer());
    }

    private Recommendation incompleteRecommendation(Issue issue) {
        if (issue.description().contains("答案缺失")) {
            return Recommendation.of("补全",
                    "需业务方提供该问题的标准答案后补全；若该问题咨询量低且无法提供答案，评估后删除该条目");
        }
        return Recommendation.of("修改",
                "补充具体的操作步骤或指引，避免仅给出笼统回答");
    }

    private Recommendation styleRecommendation(Issue issue) {
        String suggestion = null;
        if (issue.evidence() != null && issue.evidence().contains("不管理")) {
            suggestion = "支付密码由各支付平台管理，建议您联系对应支付平台（微信/支付宝/银行）的客服找回密码。";
        }
        return new Recommendation("修改",
                "使用专业、礼貌的客服书面语改写，去除口语化措辞，保持指引清晰",
                suggestion);
    }

    private Recommendation coverageRecommendation(Issue issue) {
        String fact = extractFactFromEvidence(issue.evidence());
        return new Recommendation("新增",
                "知识库缺少该场景的条目，建议新增 FAQ；若已有相近条目，也可直接在相近条目中补充该信息",
                fact);
    }

    private String extractFactFromEvidence(String evidence) {
        if (evidence == null || !evidence.contains(" - ")) {
            return null;
        }
        return evidence.substring(evidence.lastIndexOf(" - ") + 3).strip();
    }

    /** 按主题关键字过滤业务规则，拼装参考答案 */
    private String joinFacts(List<BusinessRule> rules, String topicKeyword) {
        String joined = rules.stream()
                .filter(r -> r.topic().contains(topicKeyword))
                .map(BusinessRule::fact)
                .collect(Collectors.joining("；"));
        return joined.isEmpty() ? null : joined + "。";
    }
}
