package com.xd.kbgovernance.llm;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * LLM 客户端缓存装饰器：基于 Caffeine 按请求内容哈希缓存响应。
 * <p>
 * 重复扫描（相同输入数据）时直接命中缓存，避免重复调用模型；
 * 带 error 字段的失败响应不缓存，保证失败请求下次重试。
 */
@Slf4j
public final class CachingLlmClient implements LlmClient {

    private final LlmClient delegate;
    private final Cache<String, String> cache;
    private final ObjectMapper objectMapper;

    public CachingLlmClient(LlmClient delegate, long maxSize, ObjectMapper objectMapper) {
        this.delegate = delegate;
        this.objectMapper = objectMapper;
        this.cache = Caffeine.newBuilder()
                .maximumSize(maxSize)
                .build();
        log.info("LLM 响应缓存已启用（Caffeine，maxSize={}）", maxSize);
    }

    @Override
    public String mode() {
        return delegate.mode();
    }

    @Override
    public String ask(String taskJson) {
        String key = sha256(taskJson);
        String cached = cache.getIfPresent(key);
        if (cached != null) {
            log.debug("LLM 缓存命中：{}", key);
            return cached;
        }
        String response = delegate.ask(taskJson);
        if (!isErrorResponse(response)) {
            cache.put(key, response);
        }
        return response;
    }

    /**
     * 失败响应（顶层含 error 字段或解析失败）不进入缓存。
     * <p>先用 indexOf 快速短路：响应中未出现 "error" 字样则必然非错误响应，
     * 避免对绝大多数成功响应做完整 JSON 解析。
     */
    private boolean isErrorResponse(String response) {
        if (response == null) {
            return true;
        }
        if (response.indexOf("\"error\"") < 0) {
            return false;
        }
        try {
            return objectMapper.readTree(response).has("error");
        } catch (Exception e) {
            return true;
        }
    }

    private String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 为 JDK 必备算法，不会发生；兜底用原文做 key
            return text;
        }
    }
}
