package com.xd.kbgovernance.web.dto;

import java.time.LocalDateTime;

/**
 * 扫描记录 DTO（API 输出）。
 */
public record ScanRecordDto(
        Long id,
        LocalDateTime scanTime,
        String llmMode,
        Long durationMs,
        int totalArticles,
        long problemArticleCount,
        int issueCount,
        long outdatedCount,
        long conflictCount,
        long incompleteCount,
        long duplicateCount,
        long styleCount,
        long coverageGapCount,
        long p0Count,
        long p1Count,
        long p2Count) {
}
