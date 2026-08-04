package com.xd.kbgovernance.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 知识库治理工具配置项。
 */
@Data
@ConfigurationProperties(prefix = "kb")
public class KbProperties {

    /** 知识库 JSON 文件路径 */
    private String articlesFile = "../file/task6_kb_articles.json";

    /** 业务规则摘要 Markdown 文件路径 */
    private String contextFile = "../file/task6_business_context.md";

    /** 输出目录 */
    private String outputDir = "output";

    private final Llm llm = new Llm();
    private final Similarity similarity = new Similarity();

    @Data
    public static class Llm {
        /** mock / openai（openai 模式下连接参数由 spring.ai.openai.* 配置） */
        private String mode = "mock";
    }

    @Data
    public static class Similarity {
        /** 问题文本相似度阈值（达到即视为疑似重复） */
        private double questionThreshold = 0.6;
        /** 答案文本相似度阈值 */
        private double answerThreshold = 0.45;
    }
}
