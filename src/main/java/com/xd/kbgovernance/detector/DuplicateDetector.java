package com.xd.kbgovernance.detector;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.xd.kbgovernance.config.KbProperties;
import com.xd.kbgovernance.llm.LlmClient;
import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.KbArticle;
import com.xd.kbgovernance.util.TextSimilarity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 重复条目检测器：
 * <ol>
 *   <li>两两计算问题/答案文本的 Jaccard 相似度，筛出疑似重复对</li>
 *   <li>交给 LLM（mock 或 real）做语义等价确认</li>
 * </ol>
 * 每个重复对只报告一次（报告在 ID 较大的条目上，关联 ID 较小的条目）。
 */
@Component
public class DuplicateDetector implements IssueDetector {

    private static final Logger log = LoggerFactory.getLogger(DuplicateDetector.class);

    private final LlmClient llmClient;
    private final KbProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DuplicateDetector(LlmClient llmClient, KbProperties properties) {
        this.llmClient = llmClient;
        this.properties = properties;
    }

    @Override
    public List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules) {
        List<Issue> issues = new ArrayList<>();
        Set<String> reportedPairs = new HashSet<>();
        double qThreshold = properties.getSimilarity().getQuestionThreshold();
        double aThreshold = properties.getSimilarity().getAnswerThreshold();

        for (int i = 0; i < articles.size(); i++) {
            for (int j = i + 1; j < articles.size(); j++) {
                KbArticle a = articles.get(i);
                KbArticle b = articles.get(j);
                double qSim = TextSimilarity.jaccard(a.question(), b.question());
                double aSim = TextSimilarity.jaccard(
                        a.answer() == null ? "" : a.answer(),
                        b.answer() == null ? "" : b.answer());
                boolean sameCategory = a.category() != null && a.category().equals(b.category());
                boolean candidate = qSim >= qThreshold || (aSim >= aThreshold && sameCategory);
                if (!candidate) {
                    continue;
                }
                if (!confirmByLlm(a, b)) {
                    continue;
                }
                String pairKey = a.id() + "|" + b.id();
                if (!reportedPairs.add(pairKey)) {
                    continue;
                }
                // 报告在 ID 较大的条目上
                KbArticle keep = a.id().compareTo(b.id()) < 0 ? a : b;
                KbArticle dup = keep == a ? b : a;
                issues.add(Issue.of(dup.id(), dup.question(), IssueType.DUPLICATE,
                        String.format("【重复条目】与 %s（\"%s\"）问题语义重复", keep.id(), keep.question()),
                        String.format("问题相似度=%.2f，答案相似度=%.2f；%s 答案：\"%s\"；%s 答案：\"%s\"",
                                qSim, aSim, a.id(), brief(a.answer()), b.id(), brief(b.answer())),
                        keep.id()));
                log.debug("发现重复对：{} <-> {}", a.id(), b.id());
            }
        }
        return issues;
    }

    private boolean confirmByLlm(KbArticle a, KbArticle b) {
        try {
            ObjectNode req = objectMapper.createObjectNode();
            req.put("task", "duplicate_check");
            req.put("q1", a.question());
            req.put("q2", b.question());
            req.put("a1", a.answer() == null ? "" : a.answer());
            req.put("a2", b.answer() == null ? "" : b.answer());
            JsonNode resp = objectMapper.readTree(llmClient.ask(req.toString()));
            return resp.path("duplicate").asBoolean(false);
        } catch (Exception e) {
            log.warn("重复确认 LLM 调用异常，跳过 {} <-> {}：{}", a.id(), b.id(), e.getMessage());
            return false;
        }
    }

    private String brief(String text) {
        if (text == null || text.isBlank()) {
            return "(空)";
        }
        return text.length() > 30 ? text.substring(0, 30) + "…" : text;
    }

    @Override
    public String name() {
        return "DuplicateDetector（重复条目检测）";
    }
}
