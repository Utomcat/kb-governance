package com.xd.kbgovernance.detector;

import com.xd.kbgovernance.config.KbProperties;
import com.xd.kbgovernance.llm.MockLlmClient;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static com.xd.kbgovernance.testutil.TestFixtures.article;
import static com.xd.kbgovernance.testutil.TestFixtures.standardRules;
import static org.assertj.core.api.Assertions.assertThat;

class DuplicateDetectorTest {

    private final DuplicateDetector detector = new DuplicateDetector(new MockLlmClient(), new KbProperties(), new ObjectMapper());

    @Test
    void flagsIdenticalQuestionPairOnce() {
        List<Issue> issues = detector.detect(List.of(
                article("KB001", "退货政策是什么？", "支持7天无理由退货，运费买家承担。", "退换货"),
                article("KB039", "退货政策是什么？", "支持30天无理由退货，运费商家承担。", "退换货")), standardRules());
        assertThat(issues).hasSize(1);
        Issue issue = issues.getFirst();
        assertThat(issue.type()).isEqualTo(IssueType.DUPLICATE);
        // 报告在 ID 较大的条目上，关联 ID 较小的条目
        assertThat(issue.articleId()).isEqualTo("KB039");
        assertThat(issue.relatedArticleId()).isEqualTo("KB001");
    }

    @Test
    void ignoresUnrelatedArticles() {
        List<Issue> issues = detector.detect(List.of(
                article("K01", "退货政策是什么？", "支持7天无理由退货。", "退换货"),
                article("K02", "怎么修改收货地址？", "发货前可在订单详情页修改收货地址。", "订单")), standardRules());
        assertThat(issues).isEmpty();
    }

    @Test
    void similarAnswersRequireSameCategory() {
        String answer = "在订单详情页点击申请售后，填写退货原因并提交，审核通过后按提示寄回商品即可。";
        // 不同分类下答案高度相似不构成候选（护栏生效）
        List<Issue> crossCategory = detector.detect(List.of(
                article("K01", "退货流程是什么？", answer, "退换货"),
                article("K02", "如何申请售后换货？", answer, "售后")), standardRules());
        assertThat(crossCategory).isEmpty();
        // 同分类下答案高度相似应检出
        List<Issue> sameCategory = detector.detect(List.of(
                article("K01", "退货流程是什么？", answer, "退换货"),
                article("K02", "如何申请售后换货？", answer, "退换货")), standardRules());
        assertThat(sameCategory).hasSize(1);
    }
}
