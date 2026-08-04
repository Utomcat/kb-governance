package com.xd.kbgovernance.detector;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.xd.kbgovernance.config.KbProperties;
import com.xd.kbgovernance.llm.LlmClient;
import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.KbArticle;
import com.xd.kbgovernance.util.DegradationSupport;
import com.xd.kbgovernance.util.ParallelTasks;
import com.xd.kbgovernance.util.TextSimilarity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 重复条目检测器：
 * <ol>
 *   <li>预计算每个条目的问题/答案二元组集合（各建一次）</li>
 *   <li>问题相似度全局两两比对（集合大小上界先剪枝）；答案相似度按分类分桶仅桶内比对</li>
 *   <li>交给 LLM（mock 或 real）做语义等价确认，候选对间通过虚拟线程并行执行</li>
 * </ol>
 * 每个重复对只报告一次（报告在 ID 较大的条目上，关联 ID 较小的条目）。
 * <p>
 * 性能优化：二元组集合预计算避免两两重复构建；上界剪枝跳过必然不达标的对；
 * 答案相似度仅在同分类内比对（与 sameCategory 护栏等价）从而降低比对规模。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public final class DuplicateDetector implements IssueDetector {

    private final LlmClient llmClient;
    private final KbProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules) {
        double qThreshold = properties.getSimilarity().getQuestionThreshold();
        double aThreshold = properties.getSimilarity().getAnswerThreshold();

        // 1. 预计算每个条目的问题/答案二元组集合（各建一次，替代原先两两比对时的重复构建）
        List<Sig> sigs = articles.stream()
                .map(a -> new Sig(a, TextSimilarity.bigramSet(a.question()), TextSimilarity.bigramSet(a.answerOrEmpty())))
                .toList();

        // 2. 候选对收集（LinkedHashMap 按 pairKey 去重并保持稳定遍历顺序）
        Map<String, Candidate> candidateMap = new LinkedHashMap<>();

        // 2a. 问题相似度（全局两两）：先用集合大小上界剪枝，再精确计算
        for (int i = 0; i < sigs.size(); i++) {
            Sig x = sigs.get(i);
            for (int j = i + 1; j < sigs.size(); j++) {
                Sig y = sigs.get(j);
                if (!TextSimilarity.couldReach(x.qSet().size(), y.qSet().size(), qThreshold)) {
                    continue;
                }
                if (TextSimilarity.jaccard(x.qSet(), y.qSet()) >= qThreshold) {
                    addCandidate(candidateMap, x, y);
                }
            }
        }

        // 2b. 答案相似度（按分类分桶，仅同分类桶内两两）：同样先剪枝再精确计算
        Map<String, List<Sig>> byCategory = new LinkedHashMap<>();
        for (Sig s : sigs) {
            String category = s.article().category();
            if (category != null) {
                byCategory.computeIfAbsent(category, k -> new ArrayList<>()).add(s);
            }
        }
        for (List<Sig> bucket : byCategory.values()) {
            for (int i = 0; i < bucket.size(); i++) {
                Sig x = bucket.get(i);
                for (int j = i + 1; j < bucket.size(); j++) {
                    Sig y = bucket.get(j);
                    if (!TextSimilarity.couldReach(x.aSet().size(), y.aSet().size(), aThreshold)) {
                        continue;
                    }
                    if (TextSimilarity.jaccard(x.aSet(), y.aSet()) >= aThreshold) {
                        addCandidate(candidateMap, x, y);
                    }
                }
            }
        }

        // 3. LLM 并行语义确认（仅对候选对调用，避免全量网络开销）
        List<Candidate> candidates = new ArrayList<>(candidateMap.values());
        int concurrency = properties.getLlm().getConcurrency();
        List<Issue> confirmed = ParallelTasks.map(candidates, this::confirmAndReport, concurrency);
        return confirmed.stream().filter(Objects::nonNull).toList();
    }

    /** 计算两路相似度并登记候选对（同一对仅登记一次，避免问题/答案双路重复命中） */
    private void addCandidate(Map<String, Candidate> candidateMap, Sig x, Sig y) {
        KbArticle a = x.article();
        KbArticle b = y.article();
        String key = pairKey(a.id(), b.id());
        if (candidateMap.containsKey(key)) {
            return;
        }
        double qSim = TextSimilarity.jaccard(x.qSet(), y.qSet());
        double aSim = TextSimilarity.jaccard(x.aSet(), y.aSet());
        candidateMap.put(key, new Candidate(a, b, qSim, aSim));
    }

    /** 以排序后的 id 组合为候选对键，保证 (a,b) 与 (b,a) 归一 */
    private String pairKey(String idA, String idB) {
        return idA.compareTo(idB) < 0 ? idA + "|" + idB : idB + "|" + idA;
    }

    /** 预计算的条目签名：问题/答案的二元组集合 */
    private record Sig(KbArticle article, Set<String> qSet, Set<String> aSet) {
    }

    /** 单个候选对：用 JDK 21 switch 模式匹配 + 记录模式解构 Candidate，再交 LLM 确认，非重复返回 null */
    private Issue confirmAndReport(Candidate candidate) {
        return switch (candidate) {
            case Candidate(var a, var b, var qSim, var aSim) -> confirm(a, b, qSim, aSim);
        };
    }

    /** 确认重复后生成 Issue（报告在 ID 较大的条目上，关联 ID 较小的条目） */
    private Issue confirm(KbArticle a, KbArticle b, double qSim, double aSim) {
        if (!confirmByLlm(a, b)) {
            return null;
        }
        log.debug("发现重复对：{} <-> {}", a.id(), b.id());
        KbArticle keep = a.id().compareTo(b.id()) < 0 ? a : b;
        KbArticle dup = keep == a ? b : a;
        return Issue.of(dup.id(), dup.question(), IssueType.DUPLICATE,
                String.format("【重复条目】与 %s（\"%s\"）问题语义重复", keep.id(), keep.question()),
                String.format("问题相似度=%.2f，答案相似度=%.2f；%s 答案：\"%s\"；%s 答案：\"%s\"",
                        qSim, aSim, a.id(), brief(a.answer()), b.id(), brief(b.answer())),
                keep.id());
    }

    /** 疑似重复候选对（预筛阶段产物） */
    private record Candidate(KbArticle a, KbArticle b, double qSim, double aSim) {
    }

    private boolean confirmByLlm(KbArticle a, KbArticle b) {
        ObjectNode req = objectMapper.createObjectNode();
        req.put("task", "duplicate_check");
        req.put("q1", a.question());
        req.put("q2", b.question());
        req.put("a1", a.answerOrEmpty());
        req.put("a2", b.answerOrEmpty());
        return DegradationSupport.ask(objectMapper, () -> llmClient.ask(req.toString()),
                        "重复确认 " + a.id() + " <-> " + b.id())
                .map(resp -> resp.path("duplicate").asBoolean(false))
                .orElse(false);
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
