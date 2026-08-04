package com.xd.kbgovernance.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 报告记录：某次扫描生成的治理报告（Markdown）与问题条目清单（JSON）全文。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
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
}
