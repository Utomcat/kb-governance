package com.xd.kbgovernance.report;

import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.Priority;
import com.xd.kbgovernance.model.Recommendation;
import lombok.Builder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 治理报告数据模型：汇总统计 + 明细。
 */
@Builder
public record ReportModel(int totalArticles, List<Finding> findings, String llmMode) {

    /**
     * 问题条目 + 对应治理建议
     */
    @Builder
    public record Finding(Issue issue, Recommendation recommendation) {
    }

    /**
     * 有问题的条目数（按 articleId 去重，含建议新增的虚拟条目不计入）
     */
    public long getProblemArticleCount() {
        return findings.stream()
                .map(f -> f.issue().articleId())
                .filter(id -> !id.startsWith("NEW-"))
                .distinct()
                .count();
    }

    /**
     * 按问题类型统计问题数量
     */
    public Map<IssueType, Long> countByType() {
        Map<IssueType, Long> map = new LinkedHashMap<>();
        for (IssueType type : IssueType.values()) {
            long count = findings.stream().filter(f -> f.issue().type() == type).count();
            map.put(type, count);
        }
        return map;
    }

    /**
     * 按优先级统计问题数量
     */
    public Map<Priority, Long> countByPriority() {
        Map<Priority, Long> map = new LinkedHashMap<>();
        for (Priority p : Priority.values()) {
            long count = findings.stream().filter(f -> f.issue().priority() == p).count();
            map.put(p, count);
        }
        return map;
    }

    /**
     * 按知识库分类统计问题数量
     */
    public Map<String, Long> countByCategory(Map<String, String> categoryById) {
        Map<String, Long> map = new LinkedHashMap<>();
        findings.stream()
                .filter(f -> !f.issue().articleId().startsWith("NEW-"))
                .map(f -> categoryById.getOrDefault(f.issue().articleId(), "未知"))
                .forEach(c -> map.merge(c, 1L, Long::sum));
        return map;
    }
}
