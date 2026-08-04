package com.xd.kbgovernance.persistence;

import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.Priority;
import com.xd.kbgovernance.persistence.entity.IssueRecord;
import com.xd.kbgovernance.persistence.entity.ReportRecord;
import com.xd.kbgovernance.persistence.entity.ScanRecord;
import com.xd.kbgovernance.persistence.mapper.GovernanceRecordMapper;
import com.xd.kbgovernance.report.ReportModel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 扫描结果持久化服务：将一次扫描的统计信息、问题明细、报告全文写入 MySQL。
 */
@Service
@RequiredArgsConstructor
public class ScanPersistenceService {

    private final ScanRecordRepository scanRepository;
    private final IssueRecordRepository issueRepository;
    private final ReportRecordRepository reportRepository;
    private final GovernanceRecordMapper recordMapper;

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
        Map<IssueType, Long> byType = model.countByType();
        Map<Priority, Long> byPriority = model.countByPriority();

        // 1. 扫描记录（统计信息）
        ScanRecord scan = ScanRecord.builder()
                .scanTime(now)
                .llmMode(model.llmMode())
                .durationMs(durationMs)
                .totalArticles(model.totalArticles())
                .problemArticleCount(model.getProblemArticleCount())
                .issueCount(model.findings().size())
                .outdatedCount(byType.getOrDefault(IssueType.OUTDATED, 0L))
                .conflictCount(byType.getOrDefault(IssueType.CONFLICT, 0L))
                .incompleteCount(byType.getOrDefault(IssueType.INCOMPLETE, 0L))
                .duplicateCount(byType.getOrDefault(IssueType.DUPLICATE, 0L))
                .styleCount(byType.getOrDefault(IssueType.STYLE, 0L))
                .coverageGapCount(byType.getOrDefault(IssueType.COVERAGE_GAP, 0L))
                .p0Count(byPriority.getOrDefault(Priority.P0, 0L))
                .p1Count(byPriority.getOrDefault(Priority.P1, 0L))
                .p2Count(byPriority.getOrDefault(Priority.P2, 0L))
                .build();
        scanRepository.save(scan);

        // 2. 问题明细（MapStruct：Issue + Recommendation → IssueRecord），回填 scanId
        List<IssueRecord> records = model.findings().stream()
                .map(f -> {
                    IssueRecord r = recordMapper.toIssueRecord(f.issue(), f.recommendation());
                    r.setScanId(scan.getId());
                    return r;
                })
                .toList();
        issueRepository.saveAll(records);

        // 3. 报告全文
        ReportRecord report = ReportRecord.builder()
                .scanId(scan.getId())
                .createdAt(now)
                .reportMarkdown(reportMarkdown)
                .issuesJson(issuesJson)
                .build();
        reportRepository.save(report);

        return scan.getId();
    }
}
