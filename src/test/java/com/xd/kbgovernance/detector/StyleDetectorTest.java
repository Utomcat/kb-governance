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

class StyleDetectorTest {

    private final StyleDetector detector = new StyleDetector(new MockLlmClient(), new KbProperties(), new ObjectMapper());

    @Test
    void flagsColloquialAnswer() {
        List<Issue> issues = detector.detect(List.of(
                article("KB031", "支付密码忘了怎么办？", "这个我们不管理哦，你自己找找看。", "支付")), standardRules());
        assertThat(issues).hasSize(1);
        assertThat(issues.getFirst().type()).isEqualTo(IssueType.STYLE);
        assertThat(issues.getFirst().description()).contains("表述问题");
        assertThat(issues.getFirst().evidence()).contains("这个我们不管理哦");
    }

    @Test
    void ignoresProfessionalAnswer() {
        List<Issue> issues = detector.detect(List.of(
                article("K01", "支付密码忘了怎么办？", "请联系对应支付平台的客服找回密码。", "支付")), standardRules());
        assertThat(issues).isEmpty();
    }

    @Test
    void skipsBlankAnswer() {
        List<Issue> issues = detector.detect(List.of(article("K01", "支付密码忘了怎么办？", "", "支付")), standardRules());
        assertThat(issues).isEmpty();
    }
}
