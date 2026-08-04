package com.xd.kbgovernance.llm;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;

/**
 * 真实 LLM 客户端：基于 Spring AI 2.0 的 ChatClient 调用模型。
 * <p>
 * ChatModel 由 Spring AI 官方自动配置（spring-ai-starter-model-openai）创建，
 * 连接参数通过 spring.ai.openai.* 配置（base-url / api-key / chat.options.model），
 * 启用开关为 kb.llm.mode=openai（与 spring.ai.model.chat 联动）。
 * 应用层另有 3 次退避重试兜底，失败时返回带 error 字段的 JSON。
 */
public class SpringAiLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(SpringAiLlmClient.class);
    private static final int MAX_RETRIES = 3;

    private static final String SYSTEM_PROMPT = """
            你是知识库质量审核专家。输入是 JSON 格式的检测任务，请严格按任务要求判断，
            只返回 JSON 结果，不要输出任何其他内容。""";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ChatClient chatClient;

    public SpringAiLlmClient(ChatModel chatModel) {
        this.chatClient = ChatClient.builder(chatModel)
                .defaultSystem(SYSTEM_PROMPT)
                .build();
        log.info("Spring AI ChatClient 已初始化：{}", chatModel.getClass().getSimpleName());
    }

    @Override
    public String mode() {
        return "openai";
    }

    @Override
    public String ask(String taskJson) {
        Exception last = null;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                String content = chatClient.prompt()
                        .user(taskJson)
                        .call()
                        .content();
                if (content != null && !content.isBlank()) {
                    return content;
                }
                throw new IllegalStateException("LLM 返回内容为空");
            } catch (Exception e) {
                last = e;
                log.warn("Spring AI 调用失败（第 {}/{} 次）：{}", attempt, MAX_RETRIES, e.getMessage());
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
}
