package com.xd.kbgovernance.detector;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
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
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 覆盖缺口检测器（反向检测）：
 * 逐条检查业务规则是否被知识库中任一条目覆盖，
 * 未覆盖的规则生成"建议新增"条目（虚拟 ID：NEW-xx）。
 * <p>
 * 覆盖判定词 = 规则主语（：前部分）+ 规则中出现的关键业务词；
 * 准确性问题（覆盖但说法错误）由过时检测负责，不在此处判定。
 */
@Component
public class CoverageDetector implements IssueDetector {

    private static final Logger log = LoggerFactory.getLogger(CoverageDetector.class);

    /** 关键业务词表：用于从规则文本中提取覆盖判定词 */
    private static final List<String> KEY_TERMS = List.of(
            "电子发票", "纸质发票", "货到付款", "优惠券", "会员", "预售",
            "退货", "换货", "退款", "发货", "快递", "物流", "到货",
            "支付", "分期", "在线客服", "电话客服", "邮件客服", "发票",
            "微信", "支付宝", "银行卡", "花呗", "信用卡");

    private final LlmClient llmClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public CoverageDetector(LlmClient llmClient) {
        this.llmClient = llmClient;
    }

    @Override
    public List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules) {
        List<String> texts = articles.stream()
                .map(a -> a.question() + " " + (a.answer() == null ? "" : a.answer()))
                .toList();
        List<Issue> issues = new ArrayList<>();
        AtomicInteger seq = new AtomicInteger(1);

        for (BusinessRule rule : rules) {
            List<String> terms = extractTerms(rule.fact());
            if (terms.isEmpty()) {
                continue;
            }
            if (isCovered(rule, terms, texts)) {
                continue;
            }
            String newId = String.format("NEW-%02d", seq.getAndIncrement());
            String suggestedQuestion = buildQuestion(rule);
            issues.add(Issue.of(newId, suggestedQuestion, IssueType.COVERAGE_GAP,
                    String.format("【覆盖缺口】业务规则 \"%s\" 未被任何知识库条目覆盖", rule.fact()),
                    "业务规则摘要：" + rule.topic() + " - " + rule.fact(), null));
            log.debug("发现覆盖缺口：{}", rule.fact());
        }
        return issues;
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

    /** 调用 LLM（mock/real）判断覆盖情况 */
    private boolean isCovered(BusinessRule rule, List<String> terms, List<String> texts) {
        try {
            ObjectNode req = objectMapper.createObjectNode();
            req.put("task", "coverage_check");
            req.put("rule", rule.fact());
            ArrayNode termArr = req.putArray("terms");
            terms.forEach(termArr::add);
            ArrayNode textArr = req.putArray("texts");
            texts.forEach(textArr::add);
            JsonNode resp = objectMapper.readTree(llmClient.ask(req.toString()));
            return resp.path("covered").asBoolean(false);
        } catch (Exception e) {
            log.warn("覆盖判断 LLM 调用异常，按未覆盖处理：{}", e.getMessage());
            return false;
        }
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
