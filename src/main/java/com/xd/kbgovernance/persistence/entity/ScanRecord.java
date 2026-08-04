package com.xd.kbgovernance.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * 扫描记录：一次治理扫描的执行信息与统计汇总。
 */
@Entity
@Table(name = "scan_record")
public class ScanRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 扫描开始时间 */
    @Column(name = "scan_time", nullable = false)
    private LocalDateTime scanTime;

    /** LLM 模式：mock / real */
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

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDateTime getScanTime() {
        return scanTime;
    }

    public void setScanTime(LocalDateTime scanTime) {
        this.scanTime = scanTime;
    }

    public String getLlmMode() {
        return llmMode;
    }

    public void setLlmMode(String llmMode) {
        this.llmMode = llmMode;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(Long durationMs) {
        this.durationMs = durationMs;
    }

    public int getTotalArticles() {
        return totalArticles;
    }

    public void setTotalArticles(int totalArticles) {
        this.totalArticles = totalArticles;
    }

    public long getProblemArticleCount() {
        return problemArticleCount;
    }

    public void setProblemArticleCount(long problemArticleCount) {
        this.problemArticleCount = problemArticleCount;
    }

    public int getIssueCount() {
        return issueCount;
    }

    public void setIssueCount(int issueCount) {
        this.issueCount = issueCount;
    }

    public long getOutdatedCount() {
        return outdatedCount;
    }

    public void setOutdatedCount(long outdatedCount) {
        this.outdatedCount = outdatedCount;
    }

    public long getConflictCount() {
        return conflictCount;
    }

    public void setConflictCount(long conflictCount) {
        this.conflictCount = conflictCount;
    }

    public long getIncompleteCount() {
        return incompleteCount;
    }

    public void setIncompleteCount(long incompleteCount) {
        this.incompleteCount = incompleteCount;
    }

    public long getDuplicateCount() {
        return duplicateCount;
    }

    public void setDuplicateCount(long duplicateCount) {
        this.duplicateCount = duplicateCount;
    }

    public long getStyleCount() {
        return styleCount;
    }

    public void setStyleCount(long styleCount) {
        this.styleCount = styleCount;
    }

    public long getCoverageGapCount() {
        return coverageGapCount;
    }

    public void setCoverageGapCount(long coverageGapCount) {
        this.coverageGapCount = coverageGapCount;
    }

    public long getP0Count() {
        return p0Count;
    }

    public void setP0Count(long p0Count) {
        this.p0Count = p0Count;
    }

    public long getP1Count() {
        return p1Count;
    }

    public void setP1Count(long p1Count) {
        this.p1Count = p1Count;
    }

    public long getP2Count() {
        return p2Count;
    }

    public void setP2Count(long p2Count) {
        this.p2Count = p2Count;
    }
}
