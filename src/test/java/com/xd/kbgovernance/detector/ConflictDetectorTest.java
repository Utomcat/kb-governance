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

class ConflictDetectorTest {

    private final ConflictDetector detector = new ConflictDetector(new MockLlmClient(), new KbProperties(), new ObjectMapper());

    @Test
    void flagsContradictoryPairBothSides() {
        List<Issue> issues = detector.detect(List.of(
                article("KB001", "退货政策是什么？", "支持7天无理由退货，退货运费由买家承担。", "退换货"),
                article("KB039", "退货政策是什么？", "支持30天无理由退货，退货运费全部商家承担。", "退换货")),
                standardRules());
        assertThat(issues).hasSize(2);
        assertThat(issues).allSatisfy(i -> assertThat(i.type()).isEqualTo(IssueType.CONFLICT));
        assertThat(issues).extracting(Issue::articleId).containsExactlyInAnyOrder("KB001", "KB039");
        // 每条 Issue 的关联ID指向对方
        Issue onKb001 = issues.stream().filter(i -> i.articleId().equals("KB001")).findFirst().orElseThrow();
        assertThat(onKb001.relatedArticleId()).isEqualTo("KB039");
        assertThat(onKb001.description()).contains("KB039");
    }

    @Test
    void ignoresConsistentAnswers() {
        List<Issue> issues = detector.detect(List.of(
                article("K01", "退货政策是什么？", "支持7天无理由退货，退货运费由买家承担。", "退换货"),
                article("K02", "七天无理由怎么退？", "本店支持7天无理由退货，非质量问题退货运费买家承担。", "退换货")),
                standardRules());
        assertThat(issues).isEmpty();
    }

    @Test
    void ignoresArticlesWithoutClaims() {
        List<Issue> issues = detector.detect(List.of(
                article("K01", "怎么注册会员？", "在官网点击注册，填写手机号即可完成注册。", "会员"),
                article("K02", "如何修改密码？", "进入个人中心-账号安全页面即可修改登录密码。", "账号")),
                standardRules());
        assertThat(issues).isEmpty();
    }
}
