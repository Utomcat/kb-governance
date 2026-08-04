package com.xd.kbgovernance.config;

import com.xd.kbgovernance.llm.LlmClient;
import com.xd.kbgovernance.llm.MockLlmClient;
import com.xd.kbgovernance.llm.SpringAiLlmClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * 应用配置：LLM 客户端根据 kb.llm.mode 注入 mock 或 openai（Spring AI）实现，默认 mock。
 * openai 模式下 ChatModel 由 Spring AI 官方自动配置创建（spring.ai.model.chat 与 kb.llm.mode 联动）。
 */
@Configuration
@EnableConfigurationProperties(KbProperties.class)
@SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
public class LlmConfig {

    /** 供检测器/Runner 使用的 tools.jackson ObjectMapper */
    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper();
    }

    @Bean
    @ConditionalOnProperty(prefix = "kb.llm", name = "mode", havingValue = "mock", matchIfMissing = true)
    public LlmClient mockLlmClient() {
        return new MockLlmClient();
    }

    @Bean
    @ConditionalOnProperty(prefix = "kb.llm", name = "mode", havingValue = "openai")
    public LlmClient springAiLlmClient(ChatModel chatMode) {
        return new SpringAiLlmClient(chatMode);
    }
}
