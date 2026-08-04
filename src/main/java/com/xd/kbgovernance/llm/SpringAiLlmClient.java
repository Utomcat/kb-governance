package com.xd.kbgovernance.llm;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * 真实 LLM 客户端：基于 RestClient 直连 OpenAI 兼容 chat/completions 接口。
 * <p>
 * 兼容两种响应结构：
 * <ul>
 *   <li>标准 OpenAI 格式：choices[0].message.content</li>
 *   <li>部分 MaaS 网关的非标准简化格式：顶层 text 字段（无 choices）</li>
 * </ul>
 * 连接参数复用 spring.ai.openai.* 配置（base-url / api-key / chat.options.model），
 * HTTP 超时由 spring.http.client.* 控制（自动配置 RestClient.Builder 继承生效）。
 * 应用层另有 3 次退避重试兜底，失败时返回带 error 字段的 JSON。
 */
@Slf4j
public class SpringAiLlmClient implements LlmClient {

    private static final int MAX_RETRIES = 3;

    private static final String SYSTEM_PROMPT = """
            你是知识库质量审核专家。输入是 JSON 格式的检测任务，请严格按任务要求判断，
            只返回 JSON 结果，不要输出任何其他内容。""";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public SpringAiLlmClient(RestClient.Builder restClientBuilder, String baseUrl, String apiKey, String model) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
        this.model = model;
        log.info("LLM 客户端已初始化（RestClient 直连，model={}，baseUrl={}）", model, baseUrl);
    }

    @Override
    public String mode() {
        return "openai";
    }

    @Override
    public String ask(String taskJson) {
        String requestBody = buildRequest(taskJson);
        Exception last = null;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                String responseBody = restClient.post()
                        .uri("/chat/completions")
                        .header("Authorization", "Bearer " + apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(requestBody)
                        .retrieve()
                        .body(String.class);
                String content = extractContent(responseBody);
                if (content != null && !content.isBlank()) {
                    return content;
                }
                throw new IllegalStateException("LLM 返回内容为空");
            } catch (Exception e) {
                last = e;
                log.warn("LLM 调用失败（第 {}/{} 次）：{}", attempt, MAX_RETRIES, e.getMessage());
                try {
                    Thread.sleep(1000L * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        ObjectNode resp = objectMapper.createObjectNode();
        resp.put("error", "LLM 调用失败: " + last.getMessage());
        return resp.toString();
    }

    /** 构造 chat/completions 请求体（system + user 两条消息） */
    private String buildRequest(String taskJson) {
        ObjectNode req = objectMapper.createObjectNode();
        req.put("model", model);
        ArrayNode messages = req.putArray("messages");
        ObjectNode system = messages.addObject();
        system.put("role", "system");
        system.put("content", SYSTEM_PROMPT);
        ObjectNode user = messages.addObject();
        user.put("role", "user");
        user.put("content", taskJson);
        return req.toString();
    }

    /**
     * 从响应体提取文本内容：优先标准 OpenAI 格式 choices[0].message.content，
     * 其次非标准简化格式顶层 text 字段；响应含 error 字段时抛异常进入重试。
     */
    private String extractContent(String responseBody) {
        JsonNode root = objectMapper.readTree(responseBody);
        if (root.has("error")) {
            throw new IllegalStateException("端点返回错误：" + root.path("error").toString());
        }
        JsonNode choices = root.path("choices");
        if (choices.isArray() && !choices.isEmpty()) {
            return choices.get(0).path("message").path("content").asString(null);
        }
        if (root.has("text")) {
            return root.path("text").asString(null);
        }
        throw new IllegalStateException("响应既无 choices 也无 text 字段：" + abbreviate(responseBody));
    }

    private String abbreviate(String text) {
        if (text == null) {
            return "(null)";
        }
        return text.length() > 200 ? text.substring(0, 200) + "…" : text;
    }
}
