package com.xd.kbgovernance.detector;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import com.xd.kbgovernance.config.KbProperties;
import com.xd.kbgovernance.llm.LlmClient;
import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.KbArticle;
import com.xd.kbgovernance.util.DegradationSupport;
import com.xd.kbgovernance.util.ParallelTasks;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 表述/风格检测器：交给 LLM 判断答案语气是否专业、可操作。
 * <p>
 * 性能优化：条目按 styleBatchSize 分批合并为单次 LLM 调用（40 条 → 4 次调用），
 * 各批次间通过虚拟线程并行执行。mock 模式下用口语化词表启发式兜底。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public final class StyleDetector implements IssueDetector {

    private final LlmClient llmClient;
    private final KbProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules) {
        List<KbArticle> candidates = articles.stream()
                .filter(a -> !a.answerBlank())
                .toList();
        List<List<KbArticle>> batches = ParallelTasks.partition(
                candidates, properties.getLlm().getStyleBatchSize());
        int concurrency = properties.getLlm().getConcurrency();

        List<List<Issue>> batchResults = ParallelTasks.map(
                batches, this::checkBatch, concurrency);

        List<Issue> issues = new ArrayList<>();
        batchResults.forEach(issues::addAll);
        return issues;
    }

    /** 单批风格检测：一次 LLM 调用判定批内全部条目；降级时不产生问题（fail-closed） */
    private List<Issue> checkBatch(List<KbArticle> batch) {
        ObjectNode req = objectMapper.createObjectNode();
        req.put("task", "style_check_batch");
        ArrayNode items = req.putArray("items");
        for (int i = 0; i < batch.size(); i++) {
            KbArticle article = batch.get(i);
            ObjectNode item = items.addObject();
            item.put("index", i);
            item.put("question", article.question());
            item.put("answer", article.answer());
        }
        return DegradationSupport.ask(objectMapper, () -> llmClient.ask(req.toString()),
                        "风格检测（本批 " + batch.size() + " 条）")
                .map(resp -> {
                    Map<Integer, JsonNode> resultByIndex = new HashMap<>();
                    resp.path("results").forEach(r -> resultByIndex.put(r.path("index").asInt(-1), r));
                    List<Issue> issues = new ArrayList<>();
                    for (int i = 0; i < batch.size(); i++) {
                        JsonNode result = resultByIndex.get(i);
                        if (result != null && result.path("hasIssue").asBoolean(false)) {
                            KbArticle article = batch.get(i);
                            String reason = result.path("reason").asString("表述不专业");
                            issues.add(Issue.of(article.id(), article.question(), IssueType.STYLE,
                                    "【表述问题】" + reason,
                                    "答案原文：\"" + article.answer() + "\"", null));
                        }
                    }
                    return issues;
                })
                .orElse(List.of());
    }

    @Override
    public String name() {
        return "StyleDetector（表述风格检测）";
    }
}
