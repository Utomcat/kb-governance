package com.xd.kbgovernance.runner;

import org.jspecify.annotations.NonNull;
import tools.jackson.databind.ObjectMapper;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 治理流程编排：加载数据 → 运行全部检测器 → 生成治理建议 → 输出报告。
 */
@Component
public class GovernanceRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(GovernanceRunner.class);

    private final KbProperties properties;
    private final KbArticleLoader articleLoader;
    private final BusinessContextParser contextParser;
    private final List<IssueDetector> detectors;
    private final RecommendationEngine recommendationEngine;
    private final MarkdownReportGenerator reportGenerator;
    private final LlmClient llmClient;
    private final ScanPersistenceService persistenceService;

    public GovernanceRunner(KbProperties properties,
                            KbArticleLoader articleLoader,
                            BusinessContextParser contextParser,
                            List<IssueDetector> detectors,
                            RecommendationEngine recommendationEngine,
                            MarkdownReportGenerator reportGenerator,
                            LlmClient llmClient,
                            ScanPersistenceService persistenceService) {
        this.properties = properties;
        this.articleLoader = articleLoader;
        this.contextParser = contextParser;
        this.detectors = detectors;
        this.recommendationEngine = recommendationEngine;
        this.reportGenerator = reportGenerator;
        this.llmClient = llmClient;
        this.persistenceService = persistenceService;
    }

    @Override
    public void run(String @NonNull ... args) throws Exception {
        long startMs = System.currentTimeMillis();
        log.info("====== 知识库条目质量治理开始（LLM 模式：{}）======", llmClient.mode());

        // 1. 加载数据
        List<KbArticle> articles = articleLoader.load(Path.of(properties.getArticlesFile()));
        List<BusinessRule> rules = contextParser.parse(Path.of(properties.getContextFile()));
        log.info("已加载知识库条目 {} 条，业务规则 {} 条", articles.size(), rules.size());

        Map<String, KbArticle> articleMap = new LinkedHashMap<>();
        articles.forEach(a -> articleMap.put(a.id(), a));
        Map<String, String> categoryById = new LinkedHashMap<>();
        articles.forEach(a -> categoryById.put(a.id(), a.category()));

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
                .map(issue -> new ReportModel.Finding(issue,
                        recommendationEngine.recommend(issue, articleMap, rules)))
                .toList();
        ReportModel model = new ReportModel(articles.size(), findings, llmClient.mode());

        // 4. 输出结果
        Path outputDir = Path.of(properties.getOutputDir());
        Files.createDirectories(outputDir);

        ObjectMapper writer = new ObjectMapper();
        Map<String, Object> jsonOutput = new LinkedHashMap<>();
        jsonOutput.put("llmMode", llmClient.mode());
        jsonOutput.put("totalArticles", articles.size());
        jsonOutput.put("problemArticleCount", model.getProblemArticleCount());
        jsonOutput.put("findings", findings);
        String issuesJsonText = writer.writerWithDefaultPrettyPrinter().writeValueAsString(jsonOutput);
        Path issuesJson = outputDir.resolve("issues.json");
        Files.writeString(issuesJson, issuesJsonText, StandardCharsets.UTF_8);

        String report = reportGenerator.generate(model, categoryById);
        Path reportFile = outputDir.resolve("governance_report.md");
        Files.writeString(reportFile, report, StandardCharsets.UTF_8);

        // 5. 持久化到 MySQL（失败不影响文件产出）
        long durationMs = System.currentTimeMillis() - startMs;
        try {
            Long scanId = persistenceService.saveScan(model, report, issuesJsonText, durationMs);
            log.info("扫描结果已写入 MySQL，扫描记录 ID：{}", scanId);
        } catch (Exception e) {
            log.error("扫描结果写入 MySQL 失败（文件产出已保留）：{}", e.getMessage(), e);
        }

        log.info("====== 治理完成：共 {} 条条目，{} 条存在问题，发现问题 {} 个，耗时 {} ms ======",
                articles.size(), model.getProblemArticleCount(), findings.size(), durationMs);
        log.info("检测结果（JSON）：{}", issuesJson.toAbsolutePath());
        log.info("治理报告（Markdown）：{}", reportFile.toAbsolutePath());
    }
}
