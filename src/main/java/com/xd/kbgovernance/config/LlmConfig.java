package com.xd.kbgovernance.config;

import com.xd.kbgovernance.llm.CachingLlmClient;
import com.xd.kbgovernance.llm.LlmClient;
import com.xd.kbgovernance.llm.MockLlmClient;
import com.xd.kbgovernance.llm.SpringAiLlmClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

/**
 * 应用配置：LLM 客户端根据 kb.llm.mode 注入 mock 或 openai（RestClient 直连）实现，默认 mock。
 * openai 模式的连接参数由 kb.llm.base-url / api-key / model 配置（支持环境变量覆盖）。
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

    /** RestClient 构建器：应用 spring.http.client.* 超时配置，避免单次 LLM 请求无限阻塞 */
    @Bean
    public RestClient.Builder restClientBuilder(
            @Value("${spring.http.client.connect-timeout:5s}") Duration connectTimeout,
            @Value("${spring.http.client.read-timeout:120s}") Duration readTimeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(requestFactory);
    }

    @Bean
    @ConditionalOnProperty(prefix = "kb.llm", name = "mode", havingValue = "mock", matchIfMissing = true)
    public LlmClient mockLlmClient(KbProperties properties) {
        return withCache(new MockLlmClient(), properties);
    }

    @Bean
    @ConditionalOnProperty(prefix = "kb.llm", name = "mode", havingValue = "openai")
    public LlmClient springAiLlmClient(RestClient.Builder restClientBuilder, KbProperties properties) {
        KbProperties.Llm llm = properties.getLlm();
        return withCache(new SpringAiLlmClient(
                restClientBuilder, llm.getBaseUrl(), llm.getApiKey(), llm.getModel()), properties);
    }

    /** 按配置决定是否包装 Caffeine 响应缓存 */
    private LlmClient withCache(LlmClient client, KbProperties properties) {
        KbProperties.Llm llm = properties.getLlm();
        return llm.isCacheEnabled() ? new CachingLlmClient(client, llm.getCacheMaxSize()) : client;
    }
}
