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
import com.xd.kbgovernance.util.FactExtractor;
import com.xd.kbgovernance.util.ParallelTasks;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 条目间矛盾检测器：
 * <ol>
 *   <li>对每个条目抽取结构化事实声明（claims）</li>
 *   <li>按声明维度分组，同维度说法不同的条目对组成候选矛盾对</li>
 *   <li>交给 LLM（mock 或 real）确认矛盾并给出矛盾点，候选对间通过虚拟线程并行执行</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConflictDetector implements IssueDetector {

    private final LlmClient llmClient;
    private final KbProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules) {
        // 1. 抽取每条目的事实声明
        Map<String, Map<String, String>> claimsById = new LinkedHashMap<>();
        for (KbArticle article : articles) {
            Map<String, String> claims = FactExtractor.extractClaims(article.answer());
            if (!claims.isEmpty()) {
                claimsById.put(article.id(), claims);
            }
        }

        // 2. 按声明维度找说法不同的候选对
        Set<String> candidatePairs = new HashSet<>();
        List<KbArticle> claimArticles = articles.stream()
                .filter(a -> claimsById.containsKey(a.id()))
                .toList();
        for (int i = 0; i < claimArticles.size(); i++) {
            for (int j = i + 1; j < claimArticles.size(); j++) {
                KbArticle a = claimArticles.get(i);
                KbArticle b = claimArticles.get(j);
                Map<String, String> ca = claimsById.get(a.id());
                Map<String, String> cb = claimsById.get(b.id());
                for (Map.Entry<String, String> e : ca.entrySet()) {
                    String vb = cb.get(e.getKey());
                    if (vb != null && !vb.equals(e.getValue())) {
                        candidatePairs.add(a.id() + "|" + b.id());
                        break;
                    }
                }
            }
        }

        // 3. LLM 并行确认矛盾并生成 Issue
        Map<String, KbArticle> byId = new LinkedHashMap<>();
        articles.forEach(a -> byId.put(a.id(), a));
        List<String> pairList = candidatePairs.stream().sorted().toList();
        int concurrency = properties.getLlm().getConcurrency();
        List<List<Issue>> pairIssues = ParallelTasks.map(
                pairList, pair -> confirmAndReport(pair, byId), concurrency);
        List<Issue> issues = new ArrayList<>();
        pairIssues.forEach(issues::addAll);
        return issues;
    }

    /** 单个候选对：LLM 确认矛盾，双方各报一条 Issue（无矛盾返回空列表） */
    private List<Issue> confirmAndReport(String pair, Map<String, KbArticle> byId) {
        String[] ids = pair.split("\\|");
        KbArticle a = byId.get(ids[0]);
        KbArticle b = byId.get(ids[1]);
        List<String> points = confirmByLlm(a, b);
        if (points.isEmpty()) {
            return List.of();
        }
        String pointsText = String.join("；", points);
        log.debug("发现矛盾对：{} <-> {}", a.id(), b.id());
        return List.of(
                Issue.of(a.id(), a.question(), IssueType.CONFLICT,
                        String.format("【与 %s 矛盾】%s", b.id(), pointsText),
                        evidence(a, b), b.id()),
                Issue.of(b.id(), b.question(), IssueType.CONFLICT,
                        String.format("【与 %s 矛盾】%s", a.id(), pointsText),
                        evidence(b, a), a.id()));
    }

    /** 调用 LLM 确认矛盾，返回矛盾点列表（空表示无矛盾） */
    private List<String> confirmByLlm(KbArticle a, KbArticle b) {
        try {
            ObjectNode req = objectMapper.createObjectNode();
            req.put("task", "conflict_check");
            req.put("q1", a.question());
            req.put("a1", a.answer() == null ? "" : a.answer());
            req.put("q2", b.question());
            req.put("a2", b.answer() == null ? "" : b.answer());
            JsonNode resp = objectMapper.readTree(llmClient.ask(req.toString()));
            List<String> points = new ArrayList<>();
            if (resp.path("conflict").asBoolean(false)) {
                resp.path("points").forEach(p -> points.add(p.asString()));
                if (points.isEmpty()) {
                    points.add("答案事实说法不一致");
                }
            }
            return points;
        } catch (Exception e) {
            log.warn("矛盾确认 LLM 调用异常，跳过 {} <-> {}：{}", a.id(), b.id(), e.getMessage());
            return List.of();
        }
    }

    private String evidence(KbArticle self, KbArticle other) {
        return String.format("本条 %s 答案：\"%s\"；对照条目 %s（\"%s\"）答案：\"%s\"",
                self.id(), brief(self.answer()), other.id(), other.question(), brief(other.answer()));
    }

    private String brief(String text) {
        if (text == null || text.isBlank()) {
            return "(空)";
        }
        return text.length() > 40 ? text.substring(0, 40) + "…" : text;
    }

    @Override
    public String name() {
        return "ConflictDetector（矛盾检测）";
    }
}
