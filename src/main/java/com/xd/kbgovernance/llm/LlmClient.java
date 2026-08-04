package com.xd.kbgovernance.llm;

/**
 * LLM 客户端统一接口。
 * <p>
 * 约定：入参与返回均为 JSON 字符串。入参必须包含 "task" 字段标明任务类型：
 * <ul>
 *   <li>duplicate_check：判断两个问题是否语义重复</li>
 *   <li>conflict_check：判断两个答案是否互相矛盾</li>
 *   <li>outdated_check：判断答案是否与业务规则冲突（过时）</li>
 *   <li>coverage_check：判断某条业务规则是否被知识库覆盖</li>
 *   <li>style_check：判断答案表述是否存在风格问题</li>
 * </ul>
 * <p>
 * JDK 21 sealed 接口：实现集合封闭（mock / openai 直连 / 缓存装饰器），
 * 便于对实现类型做穷举式 switch 模式匹配，也明确了扩展边界。
 */
public sealed interface LlmClient permits MockLlmClient, SpringAiLlmClient, CachingLlmClient {

    /** 当前模式：mock / real */
    String mode();

    /**
     * 发送结构化任务，返回 JSON 字符串结果。
     */
    String ask(String taskJson);
}
