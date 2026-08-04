package com.xd.kbgovernance.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * 报告记录：某次扫描生成的治理报告（Markdown）与问题条目清单（JSON）全文。
 */
@Entity
@Table(name = "report_record", indexes = {
        @Index(name = "idx_report_scan_id", columnList = "scan_id")
})
public class ReportRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 所属扫描记录ID */
    @Column(name = "scan_id", nullable = false)
    private Long scanId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 治理报告 Markdown 全文 */
    @Lob
    @Column(name = "report_markdown", columnDefinition = "longtext")
    private String reportMarkdown;

    /** 问题条目清单 JSON 全文（与 output/issues.json 内容一致） */
    @Lob
    @Column(name = "issues_json", columnDefinition = "longtext")
    private String issuesJson;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getScanId() {
        return scanId;
    }

    public void setScanId(Long scanId) {
        this.scanId = scanId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getReportMarkdown() {
        return reportMarkdown;
    }

    public void setReportMarkdown(String reportMarkdown) {
        this.reportMarkdown = reportMarkdown;
    }

    public String getIssuesJson() {
        return issuesJson;
    }

    public void setIssuesJson(String issuesJson) {
        this.issuesJson = issuesJson;
    }
}
