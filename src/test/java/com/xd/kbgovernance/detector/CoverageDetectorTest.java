package com.xd.kbgovernance.detector;

import com.xd.kbgovernance.config.KbProperties;
import com.xd.kbgovernance.llm.MockLlmClient;
import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static com.xd.kbgovernance.testutil.TestFixtures.article;
import static org.assertj.core.api.Assertions.assertThat;

class CoverageDetectorTest {

    private final CoverageDetector detector = new CoverageDetector(new MockLlmClient(), new KbProperties(), new ObjectMapper());

    private final List<BusinessRule> rules = List.of(
            new BusinessRule("客服渠道", "邮件客服：24 小时内回复", false),
            new BusinessRule("发票", "支持电子发票（订单详情页申请）", false));

    @Test
    void flagsUncoveredRuleAsNewEntry() {
        // 知识库条目覆盖发票，但完全没有提到邮件客服
        List<Issue> issues = detector.detect(List.of(
                article("K01", "怎么开发票？", "在订单详情页可以申请开具电子发票。", "发票")), rules);
        assertThat(issues).hasSize(1);
        Issue gap = issues.getFirst();
        assertThat(gap.type()).isEqualTo(IssueType.COVERAGE_GAP);
        assertThat(gap.articleId()).isEqualTo("NEW-01");
        assertThat(gap.question()).isEqualTo("邮件客服是怎么规定的？");
        assertThat(gap.description()).contains("邮件客服：24 小时内回复");
    }

    @Test
    void noGapWhenAllRulesCovered() {
        List<Issue> issues = detector.detect(List.of(
                article("K01", "怎么开发票？", "在订单详情页可以申请开具电子发票。", "发票"),
                article("K02", "邮件客服多久回复？", "邮件客服会在24小时内回复您的问题。", "客服")), rules);
        assertThat(issues).isEmpty();
    }
}
