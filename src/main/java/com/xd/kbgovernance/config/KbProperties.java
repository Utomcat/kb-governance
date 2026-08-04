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
    private String articlesFile = "file/task6_kb_articles.json";

    /** 业务规则摘要 Markdown 文件路径 */
    private String contextFile = "file/task6_business_context.md";

    /** 输出目录 */
    private String outputDir = "output";

    private final Llm llm = new Llm();
    private final Similarity similarity = new Similarity();

    @Data
    public static class Llm {
        /** mock / openai（openai 模式下连接参数由下方 baseUrl/apiKey/model 配置） */
        private String mode = "mock";
        /** OpenAI 兼容接口地址（openai 模式） */
        private String baseUrl = "https://ws-pc6kgqkr5hhtgyvu.cn-beijing.maas.aliyuncs.com/compatible-mode/v1";
        /** API Key（openai 模式，建议用环境变量 DASHSCOPE_OPENAI_API_KEY 注入） */
        private String apiKey = "";
        /** 模型名（openai 模式，建议用环境变量 MODEL_NAME 覆盖） */
        private String model = "qwen-max";
        /** LLM 调用最大并发数（虚拟线程 + Semaphore 限流） */
        private int concurrency = 6;
        /** 是否启用 LLM 响应缓存（Caffeine） */
        private boolean cacheEnabled = true;
        /** LLM 响应缓存最大条数 */
        private long cacheMaxSize = 1000;
        /** 风格检测批量大小（每批合并的条目数） */
        private int styleBatchSize = 10;
        /** 覆盖检测批量大小（每批合并的规则数） */
        private int coverageBatchSize = 5;
        /** LLM 调用失败最大重试次数 */
        private int retryTimes = 3;
        /** LLM 重试基础退避时长（毫秒，按次数线性递增） */
        private long retryDelayMs = 1000;
    }

    @Data
    public static class Similarity {
        /** 问题文本相似度阈值（达到即视为疑似重复） */
        private double questionThreshold = 0.6;
        /** 答案文本相似度阈值 */
        private double answerThreshold = 0.45;
    }
}
