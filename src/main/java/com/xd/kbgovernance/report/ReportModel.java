package com.xd.kbgovernance.report;

import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.Priority;
import com.xd.kbgovernance.model.Recommendation;
import lombok.Builder;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 治理报告数据模型：汇总统计 + 明细。
 * <p>
 * 统计在构建时一次遍历 findings 计算并缓存为不可变 {@link ScanStatistics}，
 * 报告生成、持久化、日志输出复用同一份统计，避免重复遍历 findings。
 */
public record ReportModel(int totalArticles, List<Finding> findings, String llmMode, ScanStatistics statistics) {

    /** 覆盖缺口建议新增条目的虚拟 articleId 前缀 */
    public static final String NEW_ARTICLE_PREFIX = "NEW-";

    /** 是否为建议新增的虚拟条目（不计入问题条目数） */
    public static boolean isVirtualArticle(String articleId) {
        return articleId != null && articleId.startsWith(NEW_ARTICLE_PREFIX);
    }

    /**
     * 问题条目 + 对应治理建议
     */
    @Builder
    public record Finding(Issue issue, Recommendation recommendation) {
    }

    /**
     * 一次扫描的统计快照（构建后不可变）：问题条目数 + 按类型/优先级计数。
     */
    public record ScanStatistics(long problemArticleCount, Map<IssueType, Long> byType, Map<Priority, Long> byPriority) {
    }

    /**
     * 工厂：一次性遍历 findings 计算统计并构建模型。
     */
    public static ReportModel of(int totalArticles, List<Finding> findings, String llmMode) {
        return new ReportModel(totalArticles, findings, llmMode, computeStatistics(findings));
    }

    private static ScanStatistics computeStatistics(List<Finding> findings) {
        Map<IssueType, Long> byType = new LinkedHashMap<>();
        for (IssueType type : IssueType.values()) {
            byType.put(type, 0L);
        }
        Map<Priority, Long> byPriority = new LinkedHashMap<>();
        for (Priority p : Priority.values()) {
            byPriority.put(p, 0L);
        }
        Set<String> problemArticleIds = new HashSet<>();
        for (Finding f : findings) {
            Issue issue = f.issue();
            byType.merge(issue.type(), 1L, Long::sum);
            byPriority.merge(issue.priority(), 1L, Long::sum);
            String id = issue.articleId();
            if (!isVirtualArticle(id)) {
                problemArticleIds.add(id);
            }
        }
        return new ScanStatistics(problemArticleIds.size(), Map.copyOf(byType), Map.copyOf(byPriority));
    }

    /**
     * 有问题的条目数（按 articleId 去重，建议新增的虚拟条目不计入）
     */
    public long getProblemArticleCount() {
        return statistics.problemArticleCount();
    }

    /**
     * 按问题类型统计问题数量
     */
    public Map<IssueType, Long> countByType() {
        return statistics.byType();
    }

    /**
     * 按优先级统计问题数量
     */
    public Map<Priority, Long> countByPriority() {
        return statistics.byPriority();
    }

    /**
     * 按知识库分类统计问题数量
     */
    public Map<String, Long> countByCategory(Map<String, String> categoryById) {
        Map<String, Long> map = new LinkedHashMap<>();
        findings.stream()
                .filter(f -> !isVirtualArticle(f.issue().articleId()))
                .map(f -> categoryById.getOrDefault(f.issue().articleId(), "未知"))
                .forEach(c -> map.merge(c, 1L, Long::sum));
        return map;
    }
}
