package com.xd.kbgovernance.service;

import com.xd.kbgovernance.config.KbProperties;
import com.xd.kbgovernance.detector.IssueDetector;
import com.xd.kbgovernance.governance.RecommendationEngine;
import com.xd.kbgovernance.llm.LlmClient;
import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.KbArticle;
import com.xd.kbgovernance.parser.BusinessContextParser;
import com.xd.kbgovernance.parser.KbArticleLoader;
import com.xd.kbgovernance.persistence.ScanPersistenceService;
import com.xd.kbgovernance.report.MarkdownReportGenerator;
import com.xd.kbgovernance.report.ReportModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识库治理扫描服务：加载数据 → 运行全部检测器 → 生成治理建议 → 输出报告 → 持久化。
 * <p>
 * 抽取自启动 Runner，使其既能随应用启动自动执行，也能经 REST API 按需触发。
 * 方法加锁（synchronized）避免并发扫描互相覆盖输出文件。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GovernanceScanService {

    private final KbProperties properties;
    private final KbArticleLoader articleLoader;
    private final BusinessContextParser contextParser;
    private final List<IssueDetector> detectors;
    private final RecommendationEngine recommendationEngine;
    private final MarkdownReportGenerator reportGenerator;
    private final LlmClient llmClient;
    private final ScanPersistenceService persistenceService;
    private final ObjectMapper objectMapper;

    /**
     * 执行一次完整扫描，返回持久化后的扫描记录 ID；写库失败时返回 null（文件产出仍保留）。
     */
    public synchronized Long runScan() {
        long startMs = System.currentTimeMillis();
        log.info("====== 知识库条目质量治理开始（LLM 模式：{}）======", llmClient.mode());

        try {
            // 1. 加载数据
            List<KbArticle> articles = articleLoader.load(Path.of(properties.getArticlesFile()));
            List<BusinessRule> rules = contextParser.parse(Path.of(properties.getContextFile()));
            log.info("已加载知识库条目 {} 条，业务规则 {} 条", articles.size(), rules.size());

            Map<String, KbArticle> articleMap = new LinkedHashMap<>();
            Map<String, String> categoryById = new LinkedHashMap<>();
            for (KbArticle article : articles) {
                articleMap.put(article.id(), article);
                categoryById.put(article.id(), article.category());
            }

            // 2. 运行全部检测器
            List<Issue> allIssues = new ArrayList<>();
            for (IssueDetector detector : detectors) {
                List<Issue> issues = detector.detect(articles, rules);
                log.info("{} 检出问题 {} 个", detector.name(), issues.size());
                allIssues.addAll(issues);
            }
            allIssues.sort(Comparator
                    .comparing(Issue::priority)
                    .thenComparing(Issue::articleId)
                    .thenComparing(Issue::type));

            // 3. 生成治理建议
            List<ReportModel.Finding> findings = allIssues.stream()
                    .map(issue -> ReportModel.Finding.builder()
                            .issue(issue)
                            .recommendation(recommendationEngine.recommend(issue, articleMap, rules))
                            .build())
                    .toList();
            ReportModel model = ReportModel.of(articles.size(), findings, llmClient.mode());

            // 4. 输出结果（按 LLM 模式分子目录：output/mock/ 或 output/openai/）
            Path outputDir = Path.of(properties.getOutputDir()).resolve(llmClient.mode());
            Files.createDirectories(outputDir);

            Map<String, Object> jsonOutput = new LinkedHashMap<>();
            jsonOutput.put("llmMode", llmClient.mode());
            jsonOutput.put("totalArticles", articles.size());
            jsonOutput.put("problemArticleCount", model.getProblemArticleCount());
            jsonOutput.put("findings", findings);
            String issuesJsonText = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(jsonOutput);
            Path issuesJson = outputDir.resolve("issues.json");
            Files.writeString(issuesJson, issuesJsonText, StandardCharsets.UTF_8);

            String report = reportGenerator.generate(model, categoryById);
            Path reportFile = outputDir.resolve("governance_report.md");
            Files.writeString(reportFile, report, StandardCharsets.UTF_8);

            // 5. 持久化到 MySQL（失败不影响文件产出）
            long durationMs = System.currentTimeMillis() - startMs;
            Long scanId = null;
            try {
                scanId = persistenceService.saveScan(model, report, issuesJsonText, durationMs);
                log.info("扫描结果已写入 MySQL，扫描记录 ID：{}", scanId);
            } catch (Exception e) {
                log.error("扫描结果写入 MySQL 失败（文件产出已保留）：{}", e.getMessage(), e);
            }

            log.info("====== 治理完成：共 {} 条条目，{} 条存在问题，发现问题 {} 个，耗时 {} ms ======",
                    articles.size(), model.getProblemArticleCount(), findings.size(), durationMs);
            log.info("检测结果（JSON）：{}", issuesJson.toAbsolutePath());
            log.info("治理报告（Markdown）：{}", reportFile.toAbsolutePath());
            return scanId;
        } catch (Exception e) {
            log.error("扫描执行失败：{}", e.getMessage(), e);
            throw new IllegalStateException("知识库治理扫描失败", e);
        }
    }
}
