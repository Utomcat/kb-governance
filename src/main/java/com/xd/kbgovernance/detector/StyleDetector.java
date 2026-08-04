package com.xd.kbgovernance.detector;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.xd.kbgovernance.llm.LlmClient;
import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.KbArticle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 表述/风格检测器：交给 LLM 判断答案语气是否专业、可操作。
 * mock 模式下用口语化词表启发式兜底。
 */
@Component
public class StyleDetector implements IssueDetector {

    private static final Logger log = LoggerFactory.getLogger(StyleDetector.class);

    private final LlmClient llmClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public StyleDetector(LlmClient llmClient) {
        this.llmClient = llmClient;
    }

    @Override
    public List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules) {
        List<Issue> issues = new ArrayList<>();
        for (KbArticle article : articles) {
            if (article.answerBlank()) {
                continue;
            }
            try {
                ObjectNode req = objectMapper.createObjectNode();
                req.put("task", "style_check");
                req.put("question", article.question());
                req.put("answer", article.answer());
                JsonNode resp = objectMapper.readTree(llmClient.ask(req.toString()));
                if (resp.path("hasIssue").asBoolean(false)) {
                    String reason = resp.path("reason").asString("表述不专业");
                    issues.add(Issue.of(article.id(), article.question(), IssueType.STYLE,
                            "【表述问题】" + reason,
                            "答案原文：\"" + article.answer() + "\"", null));
                }
            } catch (Exception e) {
                log.warn("风格检测 LLM 调用异常，跳过 {}：{}", article.id(), e.getMessage());
            }
        }
        return issues;
    }

    @Override
    public String name() {
        return "StyleDetector（表述风格检测）";
    }
}
