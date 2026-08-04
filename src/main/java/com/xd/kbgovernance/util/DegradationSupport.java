package com.xd.kbgovernance.util;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;

/**
 * LLM 结果统一降级支持：集中识别"调用异常 / 响应含 error 字段 / 响应为空 / 解析失败"
 * 四类降级场景并统一记录日志，各检测器据此以一致的 fail-closed 语义兜底，
 * 避免散落且不一致的 try-catch（此前覆盖检测异常时会误报覆盖缺口）。
 * <p>
 * 约定：返回值 {@link Optional#empty()} 表示已降级，调用方应给出保守结果
 * （不产生新问题/按已覆盖处理），而非抛出异常中断整轮扫描。
 */
@Slf4j
public final class DegradationSupport {

    private DegradationSupport() {
    }

    /** 可抛异常的 LLM 调用（返回原始响应文本）。 */
    @FunctionalInterface
    public interface LlmCall {
        String call() throws Exception;
    }

    /**
     * 执行一次 LLM 调用并解析为 JSON；调用抛异常、响应为空、响应含 error 字段或解析失败时
     * 记录 WARN 并返回 empty（已降级）。
     *
     * @param objectMapper JSON 解析器
     * @param llmCall      LLM 调用（返回响应文本）
     * @param context      日志上下文（描述本次调用，如"重复确认 KB001<->KB039"）
     */
    public static Optional<JsonNode> ask(ObjectMapper objectMapper, LlmCall llmCall, String context) {
        String response;
        try {
            response = llmCall.call();
        } catch (Exception e) {
            log.warn("{}：LLM 调用异常，降级处理：{}", context, e.getMessage());
            return Optional.empty();
        }
        return parse(objectMapper, response, context);
    }

    /**
     * 解析 LLM 响应为 JSON；响应为空、含 error 字段或解析失败时记录 WARN 并返回 empty。
     */
    public static Optional<JsonNode> parse(ObjectMapper objectMapper, String response, String context) {
        if (response == null || response.isBlank()) {
            log.warn("{}：LLM 响应为空，降级处理", context);
            return Optional.empty();
        }
        try {
            JsonNode node = objectMapper.readTree(response);
            if (node.has("error")) {
                log.warn("{}：LLM 返回错误响应，降级处理：{}", context, node.path("error").toString());
                return Optional.empty();
            }
            return Optional.of(node);
        } catch (Exception e) {
            log.warn("{}：LLM 响应解析失败，降级处理：{}", context, e.getMessage());
            return Optional.empty();
        }
    }
}
