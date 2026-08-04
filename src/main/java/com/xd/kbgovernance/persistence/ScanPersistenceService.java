package com.xd.kbgovernance.persistence;

import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.Priority;
import com.xd.kbgovernance.model.Recommendation;
import com.xd.kbgovernance.persistence.entity.IssueRecord;
import com.xd.kbgovernance.persistence.entity.ReportRecord;
import com.xd.kbgovernance.persistence.entity.ScanRecord;
import com.xd.kbgovernance.report.ReportModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 扫描结果持久化服务：将一次扫描的统计信息、问题明细、报告全文写入 MySQL。
 */
@Service
public class ScanPersistenceService {

    private final ScanRecordRepository scanRepository;
    private final IssueRecordRepository issueRepository;
    private final ReportRecordRepository reportRepository;

    public ScanPersistenceService(ScanRecordRepository scanRepository,
                                  IssueRecordRepository issueRepository,
                                  ReportRecordRepository reportRepository) {
        this.scanRepository = scanRepository;
        this.issueRepository = issueRepository;
        this.reportRepository = reportRepository;
    }

    /**
     * 保存一次扫描的全部结果，返回扫描记录ID。
     *
     * @param model         报告数据模型（含统计与明细）
     * @param reportMarkdown 治理报告 Markdown 全文
     * @param issuesJson     问题条目清单 JSON 全文
     * @param durationMs     扫描耗时（毫秒）
     */
    @Transactional
    public Long saveScan(ReportModel model, String reportMarkdown, String issuesJson, long durationMs) {
        LocalDateTime now = LocalDateTime.now();

        // 1. 扫描记录（统计信息）
        ScanRecord scan = new ScanRecord();
        scan.setScanTime(now);
        scan.setLlmMode(model.llmMode());
        scan.setDurationMs(durationMs);
        scan.setTotalArticles(model.totalArticles());
        scan.setProblemArticleCount(model.getProblemArticleCount());
        scan.setIssueCount(model.findings().size());
        scan.setOutdatedCount(model.countByType().getOrDefault(IssueType.OUTDATED, 0L));
        scan.setConflictCount(model.countByType().getOrDefault(IssueType.CONFLICT, 0L));
        scan.setIncompleteCount(model.countByType().getOrDefault(IssueType.INCOMPLETE, 0L));
        scan.setDuplicateCount(model.countByType().getOrDefault(IssueType.DUPLICATE, 0L));
        scan.setStyleCount(model.countByType().getOrDefault(IssueType.STYLE, 0L));
        scan.setCoverageGapCount(model.countByType().getOrDefault(IssueType.COVERAGE_GAP, 0L));
        scan.setP0Count(model.countByPriority().getOrDefault(Priority.P0, 0L));
        scan.setP1Count(model.countByPriority().getOrDefault(Priority.P1, 0L));
        scan.setP2Count(model.countByPriority().getOrDefault(Priority.P2, 0L));
        scanRepository.save(scan);

        // 2. 问题明细
        List<IssueRecord> records = new ArrayList<>();
        for (ReportModel.Finding finding : model.findings()) {
            Issue issue = finding.issue();
            Recommendation rec = finding.recommendation();
            IssueRecord record = new IssueRecord();
            record.setScanId(scan.getId());
            record.setArticleId(issue.articleId());
            record.setQuestion(issue.question());
            record.setIssueType(issue.type().name());
            record.setPriority(issue.priority().name());
            record.setDescription(issue.description());
            record.setEvidence(issue.evidence());
            record.setRelatedArticleId(issue.relatedArticleId());
            if (rec != null) {
                record.setRecommendationAction(rec.action());
                record.setRecommendationDetail(rec.detail());
                record.setSuggestedAnswer(rec.suggestedAnswer());
            }
            records.add(record);
        }
        issueRepository.saveAll(records);

        // 3. 报告全文
        ReportRecord report = new ReportRecord();
        report.setScanId(scan.getId());
        report.setCreatedAt(now);
        report.setReportMarkdown(reportMarkdown);
        report.setIssuesJson(issuesJson);
        reportRepository.save(report);

        return scan.getId();
    }
}
