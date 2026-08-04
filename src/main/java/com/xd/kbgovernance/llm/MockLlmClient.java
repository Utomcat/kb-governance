package com.xd.kbgovernance.llm;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import com.xd.kbgovernance.util.FactExtractor;
import com.xd.kbgovernance.util.TextSimilarity;

import java.util.List;
import java.util.Map;

/**
 * Mock LLM 客户端：用确定性启发式规则模拟 LLM 返回。
 * <p>
 * 保证无网络环境下完整跑通全流程，且结果可复现，用于演示与单元测试。
 */
@SuppressWarnings("unused")
public final class MockLlmClient implements LlmClient {

    private static final List<String> STYLE_MARKERS = List.of("哦", "哈", "亲", "嘛", "不管理", "不归我们管");

    private final ObjectMapper objectMapper;

    /** 供单元测试使用，自建 ObjectMapper */
    public MockLlmClient() {
        this(new ObjectMapper());
    }

    /** 生产环境由 LlmConfig 注入共享 ObjectMapper */
    public MockLlmClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String mode() {
        return "mock";
    }

    @Override
    public String ask(String taskJson) {
        try {
            JsonNode req = objectMapper.readTree(taskJson);
            String task = req.path("task").asString();
            return switch (task) {
                case "duplicate_check" -> duplicateCheck(req);
                case "conflict_check" -> conflictCheck(req);
                case "outdated_check" -> outdatedCheck(req);
                case "coverage_check" -> coverageCheck(req);
                case "style_check" -> styleCheck(req);
                case "coverage_check_batch" -> coverageCheckBatch(req);
                case "style_check_batch" -> styleCheckBatch(req);
                default -> error("未知任务类型: " + task);
            };
        } catch (Exception e) {
            return error("mock 解析失败: " + e.getMessage());
        }
    }

    /** 重复判断：问题相似度 >=0.6 或答案相似度 >=0.45 视为重复 */
    private String duplicateCheck(JsonNode req) {
        String q1 = req.path("q1").asString();
        String q2 = req.path("q2").asString();
        String a1 = req.path("a1").asString("");
        String a2 = req.path("a2").asString("");
        double qSim = TextSimilarity.jaccard(q1, q2);
        double aSim = TextSimilarity.jaccard(a1, a2);
        boolean duplicate = qSim >= 0.6 || aSim >= 0.45;
        ObjectNode resp = objectMapper.createObjectNode();
        resp.put("duplicate", duplicate);
        resp.put("reason", String.format("问题相似度=%.2f，答案相似度=%.2f", qSim, aSim));
        return resp.toString();
    }

    /** 矛盾判断：对比两条答案抽取出的事实声明，任一维度说法不同即矛盾 */
    private String conflictCheck(JsonNode req) {
        Map<String, String> c1 = FactExtractor.extractClaims(req.path("a1").asString());
        Map<String, String> c2 = FactExtractor.extractClaims(req.path("a2").asString());
        ObjectNode resp = objectMapper.createObjectNode();
        ArrayNode points = resp.putArray("points");
        boolean conflict = false;
        for (Map.Entry<String, String> e : c1.entrySet()) {
            String v2 = c2.get(e.getKey());
            if (v2 != null && !v2.equals(e.getValue())) {
                conflict = true;
                points.add(e.getKey() + "：" + e.getValue() + " vs " + v2);
            }
        }
        resp.put("conflict", conflict);
        return resp.toString();
    }

    /** 过时判断（兜底）：mock 模式下保守返回 false，过时主要由规则引擎判定 */
    private String outdatedCheck(JsonNode req) {
        ObjectNode resp = objectMapper.createObjectNode();
        resp.put("outdated", false);
        resp.put("reason", "mock 模式：规则引擎未命中，保守判定为未过时");
        return resp.toString();
    }

    /** 覆盖判断：任一判定词出现在任一条目文本中即视为已覆盖 */
    private String coverageCheck(JsonNode req) {
        return coverageCheckWithTexts(req, req.path("texts"));
    }

    /** 覆盖判断核心逻辑（texts 单独传入，便于批量复用） */
    private String coverageCheckWithTexts(JsonNode req, JsonNode texts) {
        JsonNode terms = req.path("terms");
        boolean covered = false;
        String matched = "";
        outer:
        for (JsonNode term : terms) {
            String t = TextSimilarity.normalize(term.asString());
            if (t.isEmpty()) {
                continue;
            }
            for (JsonNode text : texts) {
                if (TextSimilarity.normalize(text.asString()).contains(t)) {
                    covered = true;
                    matched = term.asString();
                    break outer;
                }
            }
        }
        ObjectNode resp = objectMapper.createObjectNode();
        resp.put("covered", covered);
        resp.put("matched", matched);
        return resp.toString();
    }

    /** 风格判断：检测口语化/不专业措辞 */
    private String styleCheck(JsonNode req) {
        String answer = req.path("answer").asString();
        ObjectNode resp = objectMapper.createObjectNode();
        for (String marker : STYLE_MARKERS) {
            if (answer.contains(marker)) {
                resp.put("hasIssue", true);
                resp.put("reason", "答案含口语化/不专业措辞：\"" + marker + "\"");
                return resp.toString();
            }
        }
        resp.put("hasIssue", false);
        resp.put("reason", "");
        return resp.toString();
    }

    /** 批量覆盖判断：逐条规则复用单条判定逻辑，按 index 返回结果 */
    private String coverageCheckBatch(JsonNode req) {
        JsonNode texts = req.path("texts");
        ObjectNode resp = objectMapper.createObjectNode();
        ArrayNode results = resp.putArray("results");
        for (JsonNode ruleItem : req.path("rules")) {
            ObjectNode single = objectMapper.createObjectNode();
            single.put("rule", ruleItem.path("rule").asString());
            single.set("terms", ruleItem.path("terms"));
            JsonNode singleResp = objectMapper.readTree(coverageCheckWithTexts(single, texts));
            ObjectNode result = results.addObject();
            result.put("index", ruleItem.path("index").asInt(-1));
            result.put("covered", singleResp.path("covered").asBoolean(false));
        }
        return resp.toString();
    }

    /** 批量风格判断：逐条复用单条判定逻辑，按 index 返回结果 */
    private String styleCheckBatch(JsonNode req) {
        ObjectNode resp = objectMapper.createObjectNode();
        ArrayNode results = resp.putArray("results");
        for (JsonNode item : req.path("items")) {
            ObjectNode single = objectMapper.createObjectNode();
            single.put("answer", item.path("answer").asString());
            JsonNode singleResp = objectMapper.readTree(styleCheck(single));
            ObjectNode result = results.addObject();
            result.put("index", item.path("index").asInt(-1));
            result.put("hasIssue", singleResp.path("hasIssue").asBoolean(false));
            result.put("reason", singleResp.path("reason").asString(""));
        }
        return resp.toString();
    }

    private String error(String message) {
        ObjectNode resp = objectMapper.createObjectNode();
        resp.put("error", message);
        return resp.toString();
    }
}
