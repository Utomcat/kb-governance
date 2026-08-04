package com.xd.kbgovernance.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * 扫描记录：一次治理扫描的执行信息与统计汇总。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Entity
@Table(name = "scan_record")
public class ScanRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 扫描开始时间 */
    @Column(name = "scan_time", nullable = false)
    private LocalDateTime scanTime;

    /** LLM 模式：mock / openai */
    @Column(name = "llm_mode", nullable = false, length = 16)
    private String llmMode;

    /** 扫描耗时（毫秒） */
    @Column(name = "duration_ms")
    private Long durationMs;

    /** 知识库总条目数 */
    @Column(name = "total_articles", nullable = false)
    private int totalArticles;

    /** 问题条目数（按 articleId 去重，不含建议新增） */
    @Column(name = "problem_article_count", nullable = false)
    private long problemArticleCount;

    /** 检出问题总数 */
    @Column(name = "issue_count", nullable = false)
    private int issueCount;

    @Column(name = "outdated_count")
    private long outdatedCount;
    @Column(name = "conflict_count")
    private long conflictCount;
    @Column(name = "incomplete_count")
    private long incompleteCount;
    @Column(name = "duplicate_count")
    private long duplicateCount;
    @Column(name = "style_count")
    private long styleCount;
    @Column(name = "coverage_gap_count")
    private long coverageGapCount;

    @Column(name = "p0_count")
    private long p0Count;
    @Column(name = "p1_count")
    private long p1Count;
    @Column(name = "p2_count")
    private long p2Count;
}
