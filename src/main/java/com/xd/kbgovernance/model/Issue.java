package com.xd.kbgovernance.model;

import lombok.Builder;

/**
 * 检测出的单条问题。
 *
 * @param articleId       问题条目ID（COVERAGE_GAP 时为建议新增条目的虚拟ID，如 NEW-01）
 * @param question        条目问题文本（覆盖缺口为建议的问题标题）
 * @param type            问题类型
 * @param description     问题描述
 * @param evidence        证据（业务规则原文 / 冲突条目ID及内容等）
 * @param priority        优先级
 * @param relatedArticleId 关联条目ID（矛盾/重复场景下的另一条），可为 null
 */
@Builder
public record Issue(
        String articleId,
        String question,
        IssueType type,
        String description,
        String evidence,
        Priority priority,
        String relatedArticleId) {

    public static Issue of(String articleId, String question, IssueType type,
                           String description, String evidence, String relatedArticleId) {
        return new Issue(articleId, question, type, description, evidence,
                type.getDefaultPriority(), relatedArticleId);
    }
}
