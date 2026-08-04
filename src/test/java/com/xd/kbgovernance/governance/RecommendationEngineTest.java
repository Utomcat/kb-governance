package com.xd.kbgovernance.governance;

import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.KbArticle;
import com.xd.kbgovernance.model.Recommendation;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static com.xd.kbgovernance.testutil.TestFixtures.article;
import static com.xd.kbgovernance.testutil.TestFixtures.standardRules;
import static org.assertj.core.api.Assertions.assertThat;

class RecommendationEngineTest {

    private final RecommendationEngine engine = new RecommendationEngine();

    @Test
    void outdatedMapsToModifyWithRuleBasedAnswer() {
        Issue issue = Issue.of("KB008", "支持货到付款吗？", IssueType.OUTDATED,
                "【违反业务规则】答案肯定 \"货到付款\"，当前规则明确：不支持：货到付款",
                "业务规则原文：\"不支持：货到付款\"", null);
        Recommendation rec = engine.recommend(issue, Map.of(), standardRules());
        assertThat(rec.action()).isEqualTo("修改");
        assertThat(rec.suggestedAnswer()).contains("微信").contains("货到付款");
    }

    @Test
    void duplicateMapsToMergeKeepingLongerAnswer() {
        KbArticle dup = article("KB039", "退货政策是什么？", "短答案", "退换货");
        KbArticle keep = article("KB001", "退货政策是什么？", "这是一段明显更完整的退货政策答案说明。", "退换货");
        Issue issue = Issue.of("KB039", "退货政策是什么？", IssueType.DUPLICATE,
                "【重复条目】与 KB001 问题语义重复", "证据", "KB001");
        Recommendation rec = engine.recommend(issue,
                Map.of("KB039", dup, "KB001", keep), standardRules());
        assertThat(rec.action()).isEqualTo("合并");
        assertThat(rec.detail()).contains("保留 KB001");
        assertThat(rec.suggestedAnswer()).isEqualTo(keep.answer());
    }

    @Test
    void conflictUsesNewerArticleAsBaseline() {
        KbArticle self = article("KB001", "退货政策是什么？", "旧说法", "退换货", LocalDate.of(2023, 1, 1));
        KbArticle other = article("KB005", "到货要多久？", "新说法", "物流", LocalDate.of(2024, 5, 1));
        Issue issue = Issue.of("KB001", "退货政策是什么？", IssueType.CONFLICT,
                "【与 KB005 矛盾】说法不一致", "证据", "KB005");
        Recommendation rec = engine.recommend(issue,
                Map.of("KB001", self, "KB005", other), standardRules());
        assertThat(rec.action()).isEqualTo("修改");
        assertThat(rec.detail()).contains("以 KB005");
        assertThat(rec.suggestedAnswer()).isEqualTo("新说法");
    }

    @Test
    void blankAnswerMapsToFillIn() {
        Issue issue = Issue.of("KB032", "商品有保修吗？", IssueType.INCOMPLETE,
                "【答案缺失】answer 为空", "证据", null);
        Recommendation rec = engine.recommend(issue, Map.of(), standardRules());
        assertThat(rec.action()).isEqualTo("补全");
    }

    @Test
    void shortAnswerMapsToModify() {
        Issue issue = Issue.of("K01", "问", IssueType.INCOMPLETE,
                "【答案过短】答案仅 3 字", "证据", null);
        Recommendation rec = engine.recommend(issue, Map.of(), standardRules());
        assertThat(rec.action()).isEqualTo("修改");
    }

    @Test
    void coverageGapMapsToNewEntryWithFact() {
        Issue issue = Issue.of("NEW-01", "邮件客服是怎么规定的？", IssueType.COVERAGE_GAP,
                "【覆盖缺口】业务规则 \"邮件客服：24 小时内回复\" 未被覆盖",
                "业务规则摘要：客服渠道 - 邮件客服：24 小时内回复", null);
        Recommendation rec = engine.recommend(issue, Map.of(), standardRules());
        assertThat(rec.action()).isEqualTo("新增");
        assertThat(rec.suggestedAnswer()).isEqualTo("邮件客服：24 小时内回复");
    }
}
