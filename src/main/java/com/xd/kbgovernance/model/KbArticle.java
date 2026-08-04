package com.xd.kbgovernance.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

import java.time.LocalDate;

/**
 * 知识库 FAQ条目。
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record KbArticle(
        String id,
        String question,
        String answer,
        String category,
        @JsonProperty("created_at") LocalDate createdAt,
        @JsonProperty("updated_at") LocalDate updatedAt) {

    public boolean answerBlank() {
        return answer == null || answer.isBlank();
    }

    /** 答案文本，null 时返回空串（避免各处重复判空） */
    public String answerOrEmpty() {
        return answer == null ? "" : answer;
    }
}
