package com.xd.kbgovernance.util;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class DegradationSupportTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesSuccessfulResponse() {
        Optional<JsonNode> result = DegradationSupport.ask(
                objectMapper, () -> "{\"duplicate\":true,\"score\":0.9}", "测试");
        assertThat(result).isPresent();
        assertThat(result.get().path("duplicate").asBoolean(false)).isTrue();
        assertThat(result.get().path("score").asDouble()).isEqualTo(0.9);
    }

    @Test
    void degradesWhenCallThrows() {
        Optional<JsonNode> result = DegradationSupport.ask(objectMapper, () -> {
            throw new IllegalStateException("连接超时");
        }, "测试");
        assertThat(result).isEmpty();
    }

    @Test
    void degradesOnBlankResponse() {
        assertThat(DegradationSupport.parse(objectMapper, null, "测试")).isEmpty();
        assertThat(DegradationSupport.parse(objectMapper, "", "测试")).isEmpty();
        assertThat(DegradationSupport.parse(objectMapper, "   ", "测试")).isEmpty();
    }

    @Test
    void degradesOnErrorResponse() {
        assertThat(DegradationSupport.parse(objectMapper,
                "{\"error\":\"LLM 调用失败: connect timeout\"}", "测试")).isEmpty();
    }

    @Test
    void nestedErrorFieldDoesNotCountAsError() {
        Optional<JsonNode> result = DegradationSupport.parse(objectMapper,
                "{\"result\":{\"error\":false}}", "测试");
        assertThat(result).isPresent();
    }

    @Test
    void degradesOnMalformedJson() {
        assertThat(DegradationSupport.parse(objectMapper, "这不是 JSON", "测试")).isEmpty();
    }
}
