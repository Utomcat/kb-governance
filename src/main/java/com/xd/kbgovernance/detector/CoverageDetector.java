package com.xd.kbgovernance.detector;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import com.xd.kbgovernance.config.KbProperties;
import com.xd.kbgovernance.llm.LlmClient;
import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.KbArticle;
import com.xd.kbgovernance.report.ReportModel;
import com.xd.kbgovernance.util.DegradationSupport;
import com.xd.kbgovernance.util.ParallelTasks;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 覆盖缺口检测器（反向检测）：
 * 逐条检查业务规则是否被知识库中任一条目覆盖，
 * 未覆盖的规则生成"建议新增"条目（虚拟 ID：NEW-xx）。
 * <p>
 * 覆盖判定词 = 规则主语（：前部分）+ 规则中出现的关键业务词；
 * 准确性问题（覆盖但说法错误）由过时检测负责，不在此处判定。
 * <p>
 * 性能优化：规则按 coverageBatchSize 分批合并为单次 LLM 调用（19 条 → 4 次调用），
 * 各批次间通过虚拟线程并行执行。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public final class CoverageDetector implements IssueDetector {

    /** 关键业务词表：用于从规则文本中提取覆盖判定词 */
    private static final List<String> KEY_TERMS = List.of(
            "电子发票", "纸质发票", "货到付款", "优惠券", "会员", "预售",
            "退货", "换货", "退款", "发货", "快递", "物流", "到货",
            "支付", "分期", "在线客服", "电话客服", "邮件客服", "发票",
            "微信", "支付宝", "银行卡", "花呗", "信用卡");

    private final LlmClient llmClient;
    private final KbProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules) {
        List<String> texts = articles.stream()
                .map(a -> a.question() + " " + a.answerOrEmpty())
                .toList();

        // 1. 提取每条规则的覆盖判定词，无判定词的规则跳过
        Map<BusinessRule, List<String>> termsByRule = new LinkedHashMap<>();
        for (BusinessRule rule : rules) {
            List<String> terms = extractTerms(rule.fact());
            if (!terms.isEmpty()) {
                termsByRule.put(rule, terms);
            }
        }

        // 2. 分批并行调用 LLM 判断覆盖情况
        Map<BusinessRule, Boolean> coveredByRule = checkCoverage(termsByRule, texts);

        // 3. 按规则原顺序生成覆盖缺口 Issue
        List<Issue> issues = new ArrayList<>();
        AtomicInteger seq = new AtomicInteger(1);
        for (BusinessRule rule : rules) {
            Boolean covered = coveredByRule.get(rule);
            if (covered == null || covered) {
                continue;
            }
            String newId = String.format(ReportModel.NEW_ARTICLE_PREFIX + "%02d", seq.getAndIncrement());
            String suggestedQuestion = buildQuestion(rule);
            issues.add(Issue.of(newId, suggestedQuestion, IssueType.COVERAGE_GAP,
                    String.format("【覆盖缺口】业务规则 \"%s\" 未被任何知识库条目覆盖", rule.fact()),
                    "业务规则摘要：" + rule.topic() + " - " + rule.fact(), null));
            log.debug("发现覆盖缺口：{}", rule.fact());
        }
        return issues;
    }

    /** 分批并行调用 LLM，返回每条规则的覆盖判定结果 */
    private Map<BusinessRule, Boolean> checkCoverage(Map<BusinessRule, List<String>> termsByRule,
                                                     List<String> texts) {
        List<BusinessRule> ruleList = new ArrayList<>(termsByRule.keySet());
        List<List<BusinessRule>> batches = ParallelTasks.partition(
                ruleList, properties.getLlm().getCoverageBatchSize());
        int concurrency = properties.getLlm().getConcurrency();

        Map<BusinessRule, Boolean> result = new LinkedHashMap<>();
        List<Map<BusinessRule, Boolean>> batchResults = ParallelTasks.map(
                batches, batch -> checkBatch(batch, termsByRule, texts), concurrency);
        batchResults.forEach(result::putAll);
        return result;
    }

    /** 单批覆盖判断：一次 LLM 调用判定批内全部规则；降级时按已覆盖处理（fail-closed，避免误报覆盖缺口） */
    private Map<BusinessRule, Boolean> checkBatch(List<BusinessRule> batch,
                                                  Map<BusinessRule, List<String>> termsByRule,
                                                  List<String> texts) {
        ObjectNode req = objectMapper.createObjectNode();
        req.put("task", "coverage_check_batch");
        ArrayNode ruleArr = req.putArray("rules");
        for (int i = 0; i < batch.size(); i++) {
            BusinessRule rule = batch.get(i);
            ObjectNode item = ruleArr.addObject();
            item.put("index", i);
            item.put("rule", rule.fact());
            ArrayNode termArr = item.putArray("terms");
            termsByRule.get(rule).forEach(termArr::add);
        }
        ArrayNode textArr = req.putArray("texts");
        texts.forEach(textArr::add);

        return DegradationSupport.ask(objectMapper, () -> llmClient.ask(req.toString()),
                        "覆盖判断（本批 " + batch.size() + " 条规则）")
                .map(resp -> {
                    Map<BusinessRule, Boolean> covered = new LinkedHashMap<>();
                    // 默认 false，按 index 回填 LLM 判定结果
                    batch.forEach(rule -> covered.put(rule, false));
                    resp.path("results").forEach(r -> {
                        int index = r.path("index").asInt(-1);
                        if (index >= 0 && index < batch.size()) {
                            covered.put(batch.get(index), r.path("covered").asBoolean(false));
                        }
                    });
                    return covered;
                })
                .orElseGet(() -> {
                    // 降级：fail-closed 按已覆盖处理，避免 LLM 异常时误报覆盖缺口
                    Map<BusinessRule, Boolean> covered = new LinkedHashMap<>();
                    batch.forEach(rule -> covered.put(rule, true));
                    return covered;
                });
    }

    /** 从规则事实中提取覆盖判定词 */
    private List<String> extractTerms(String fact) {
        List<String> terms = new ArrayList<>();
        String subject = fact;
        String complement = "";
        if (fact.contains("：")) {
            subject = fact.substring(0, fact.indexOf("：")).strip();
            complement = fact.substring(fact.indexOf("：") + 1).strip();
        }
        // "支持/不支持"开头的，真正主题在冒号后
        if (("支持".equals(subject) || "不支持".equals(subject)) && !complement.isEmpty()) {
            terms.add(complement.replaceAll("[（(].*", "").strip());
        } else if (!subject.isEmpty() && !"支持".equals(subject) && !"不支持".equals(subject)) {
            terms.add(subject);
            if (complement.length() >= 4) {
                terms.add(complement.replaceAll("[（(].*", "").strip());
            }
        }
        for (String term : KEY_TERMS) {
            if (fact.contains(term) && !terms.contains(term)) {
                terms.add(term);
            }
        }
        return terms;
    }

    private String buildQuestion(BusinessRule rule) {
        String fact = rule.fact();
        if (fact.contains("：")) {
            String subject = fact.substring(0, fact.indexOf("：")).strip();
            if (!"支持".equals(subject) && !"不支持".equals(subject)) {
                return subject + "是怎么规定的？";
            }
        }
        return rule.topic() + "是怎么规定的？";
    }

    @Override
    public String name() {
        return "CoverageDetector（覆盖缺口检测）";
    }
}
