package com.xd.kbgovernance.report;

import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.Priority;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReportModelTest {

    private ReportModel.Finding finding(String articleId, IssueType type) {
        return ReportModel.Finding.builder()
                .issue(Issue.of(articleId, "问题", type, "描述", null, null))
                .build();
    }

    private ReportModel sampleModel() {
        return ReportModel.of(10, List.of(
                finding("KB001", IssueType.OUTDATED),
                finding("KB001", IssueType.STYLE),
                finding("KB002", IssueType.CONFLICT),
                finding("NEW-01", IssueType.COVERAGE_GAP)), "mock");
    }

    @Test
    void computesStatisticsSnapshotOnce() {
        ReportModel model = sampleModel();

        // 虚拟条目 NEW-01 不计入问题条目数；KB001 两条问题只算 1 条
        assertThat(model.getProblemArticleCount()).isEqualTo(2);

        assertThat(model.countByType())
                .containsEntry(IssueType.OUTDATED, 1L)
                .containsEntry(IssueType.STYLE, 1L)
                .containsEntry(IssueType.CONFLICT, 1L)
                .containsEntry(IssueType.COVERAGE_GAP, 1L)
                .containsEntry(IssueType.INCOMPLETE, 0L)
                .containsEntry(IssueType.DUPLICATE, 0L);

        // OUTDATED/CONFLICT 默认 P0，STYLE/COVERAGE_GAP 默认 P2
        assertThat(model.countByPriority())
                .containsEntry(Priority.P0, 2L)
                .containsEntry(Priority.P1, 0L)
                .containsEntry(Priority.P2, 2L);
    }

    @Test
    void emptyFindingsProduceZeroStatistics() {
        ReportModel model = ReportModel.of(5, List.of(), "mock");
        assertThat(model.getProblemArticleCount()).isZero();
        assertThat(model.countByType()).hasSize(IssueType.values().length)
                .containsValue(0L);
        assertThat(model.countByPriority()).hasSize(Priority.values().length)
                .containsValue(0L);
    }

    @Test
    void countByCategoryExcludesVirtualArticles() {
        Map<String, Long> byCategory = sampleModel().countByCategory(
                Map.of("KB001", "物流", "KB002", "会员"));
        assertThat(byCategory)
                .containsEntry("物流", 2L)
                .containsEntry("会员", 1L)
                .hasSize(2);
    }

    @Test
    void countByCategoryUsesUnknownForMissingMapping() {
        Map<String, Long> byCategory = sampleModel().countByCategory(Map.of("KB001", "物流"));
        assertThat(byCategory).containsEntry("未知", 1L);
    }

    @Test
    void virtualArticleDetection() {
        assertThat(ReportModel.isVirtualArticle("NEW-01")).isTrue();
        assertThat(ReportModel.isVirtualArticle("KB001")).isFalse();
        assertThat(ReportModel.isVirtualArticle(null)).isFalse();
    }
}
