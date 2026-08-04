package com.xd.kbgovernance.detector;

import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.xd.kbgovernance.testutil.TestFixtures.article;
import static com.xd.kbgovernance.testutil.TestFixtures.standardRules;
import static org.assertj.core.api.Assertions.assertThat;

class IncompleteDetectorTest {

    private final IncompleteDetector detector = new IncompleteDetector();

    @Test
    void flagsBlankAnswer() {
        List<Issue> issues = detector.detect(List.of(article("KB032", "商品有保修吗？", "", "售后")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().type()).isEqualTo(IssueType.INCOMPLETE);
        assertThat(issues.getFirst().description()).contains("答案缺失");
    }

    @Test
    void flagsTooShortAnswer() {
        List<Issue> issues = detector.detect(List.of(article("K01", "问", "短答", "订单")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().description()).contains("答案过短");
    }

    @Test
    void ignoresNormalAnswer() {
        List<Issue> issues = detector.detect(
                List.of(article("K01", "怎么查看物流？", "在订单详情页点击查看物流即可看到最新物流信息。", "物流")),
                standardRules());
        assertThat(issues).isEmpty();
    }
}
