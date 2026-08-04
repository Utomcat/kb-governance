package com.xd.kbgovernance.report;

import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.Priority;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Markdown 治理报告生成器：面向业务方的体检报告。
 */
@Component
public class MarkdownReportGenerator {

    public String generate(ReportModel model, Map<String, String> categoryById) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 知识库条目质量治理报告\n\n");
        sb.append("> 生成时间：")
                .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
                .append("　|　检测模式：").append(model.llmMode()).append("\n\n");

        appendSummary(sb, model);
        appendDistribution(sb, model, categoryById);
        appendP0List(sb, model);
        appendDetails(sb, model);
        appendCoverageGaps(sb, model);
        appendFollowUp(sb);
        return sb.toString();
    }

    private void appendSummary(StringBuilder sb, ReportModel model) {
        long problems = model.getProblemArticleCount();
        int total = model.totalArticles();
        sb.append("## 一、执行摘要\n\n");
        sb.append(String.format("- 知识库条目总数：**%d** 条%n", total));
        sb.append(String.format("- 存在问题的条目：**%d** 条（问题率 %.0f%%）%n",
                problems, total == 0 ? 0 : problems * 100.0 / total));
        sb.append(String.format("- 发现问题总数：**%d** 个（一条条目可能命中多个问题）%n", model.findings().size()));
        Map<Priority, Long> byPriority = model.countByPriority();
        sb.append(String.format("- 优先级分布：**P0 %d 个**（立即处理）| **P1 %d 个**（本周处理）| **P2 %d 个**（排期处理）%n",
                byPriority.get(Priority.P0), byPriority.get(Priority.P1), byPriority.get(Priority.P2)));
        sb.append("\n");
    }

    private void appendDistribution(StringBuilder sb, ReportModel model, Map<String, String> categoryById) {
        sb.append("## 二、问题分布\n\n");
        sb.append("### 按问题类型\n\n");
        sb.append("| 问题类型 | 优先级 | 数量 |\n|---|---|---|\n");
        model.countByType().forEach((type, count) ->
                sb.append(String.format("| %s | %s | %d |%n",
                        type.getLabel(), type.getDefaultPriority(), count)));
        sb.append("\n### 按知识库分类\n\n");
        sb.append("| 分类 | 问题数 |\n|---|---|\n");
        model.countByCategory(categoryById).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .forEach(e -> sb.append(String.format("| %s | %d |%n", e.getKey(), e.getValue())));
        sb.append("\n");
    }

    private void appendP0List(StringBuilder sb, ReportModel model) {
        List<ReportModel.Finding> p0 = model.findings().stream()
                .filter(f -> f.issue().priority() == Priority.P0)
                .sorted(Comparator.comparing(f -> f.issue().articleId()))
                .toList();
        sb.append("## 三、优先处理清单（P0）\n\n");
        if (p0.isEmpty()) {
            sb.append("无 P0 级问题。\n\n");
            return;
        }
        sb.append("| 条目 | 问题 | 治理动作 | 预计工作量 |\n|---|---|---|---|\n");
        for (ReportModel.Finding f : p0) {
            sb.append(String.format("| %s | %s | %s | 5-10 分钟/条 |%n",
                    f.issue().articleId(),
                    brief(f.issue().description()),
                    f.recommendation().action()));
        }
        sb.append("\n");
    }

    private void appendDetails(StringBuilder sb, ReportModel model) {
        sb.append("## 四、问题明细与治理建议\n\n");
        List<ReportModel.Finding> sorted = model.findings().stream()
                .sorted(Comparator
                        .comparing((ReportModel.Finding f) -> f.issue().priority())
                        .thenComparing(f -> f.issue().articleId()))
                .toList();
        Priority current = null;
        for (ReportModel.Finding f : sorted) {
            if (f.issue().priority() != current) {
                current = f.issue().priority();
                sb.append(String.format("### %s（%s）%n%n", current, current.getDescription()));
            }
            sb.append(String.format("**[%s] %s**　（%s）%n%n",
                    f.issue().articleId(), f.issue().question(), f.issue().type().getLabel()));
            sb.append("- 问题：").append(f.issue().description()).append("\n");
            if (f.issue().evidence() != null && !f.issue().evidence().isBlank()) {
                sb.append("- 证据：").append(f.issue().evidence()).append("\n");
            }
            sb.append("- 建议动作：**").append(f.recommendation().action()).append("** — ")
                    .append(f.recommendation().detail()).append("\n");
            if (f.recommendation().suggestedAnswer() != null) {
                sb.append("- 参考答案：").append(f.recommendation().suggestedAnswer()).append("\n");
            }
            sb.append("\n");
        }
    }

    private void appendCoverageGaps(StringBuilder sb, ReportModel model) {
        List<ReportModel.Finding> gaps = model.findings().stream()
                .filter(f -> f.issue().type() == IssueType.COVERAGE_GAP)
                .toList();
        sb.append("## 五、覆盖缺口与建议新增条目\n\n");
        if (gaps.isEmpty()) {
            sb.append("业务规则均已被知识库覆盖。\n\n");
            return;
        }
        sb.append("| 建议ID | 建议问题 | 建议答案 |\n|---|---|---|\n");
        for (ReportModel.Finding f : gaps) {
            sb.append(String.format("| %s | %s | %s |%n",
                    f.issue().articleId(),
                    f.issue().question(),
                    f.recommendation().suggestedAnswer() == null ? "（待业务方补充）" : f.recommendation().suggestedAnswer()));
        }
        sb.append("\n");
    }

    private void appendFollowUp(StringBuilder sb) {
        sb.append("## 六、后续建议\n\n");
        sb.append("1. 按 P0 → P1 → P2 顺序处理，P0 问题直接面向用户输出错误信息，建议 1-2 个工作日内完成。\n");
        sb.append("2. 合并/删除条目时同步检查线上机器人检索配置，避免引用失效。\n");
        sb.append("3. 建立定期巡检机制：本工具可每月运行一次，将新增条目纳入同样检测流程。\n");
        sb.append("4. 业务规则变更时（如活动、政策调整），同步更新知识库并在变更说明中登记。\n");
    }

    private String brief(String text) {
        return text.length() > 40 ? text.substring(0, 40) + "…" : text;
    }
}
