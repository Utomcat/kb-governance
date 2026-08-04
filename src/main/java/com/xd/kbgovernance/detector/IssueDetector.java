package com.xd.kbgovernance.detector;

import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.KbArticle;

import java.util.List;

/**
 * 问题检测器统一接口。每种问题类型一个实现，由 Spring 自动收集为检测器链。
 * <p>
 * JDK 21 sealed 接口：六类检测器构成封闭集合，明确扩展边界。
 */
public sealed interface IssueDetector
        permits ConflictDetector, CoverageDetector, DuplicateDetector,
        IncompleteDetector, OutdatedRuleDetector, StyleDetector {

    /**
     * 扫描知识库，返回发现的问题列表。
     *
     * @param articles 全部 FAQ 条目
     * @param rules    解析后的业务规则
     */
    List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules);

    /** 检测器名称（用于日志与报告） */
    String name();
}
