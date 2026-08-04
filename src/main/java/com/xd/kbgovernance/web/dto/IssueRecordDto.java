package com.xd.kbgovernance.web.dto;

/**
 * 问题条目 DTO（API 输出）。
 */
public record IssueRecordDto(
        Long id,
        Long scanId,
        String articleId,
        String question,
        String issueType,
        String priority,
        String description,
        String evidence,
        String relatedArticleId,
        String recommendationAction,
        String recommendationDetail,
        String suggestedAnswer) {
}
