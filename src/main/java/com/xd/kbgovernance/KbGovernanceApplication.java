package com.xd.kbgovernance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 知识库条目质量治理工具入口。
 * <p>
 * 运行方式：
 * <pre>
 * mvn spring-boot:run                                        # 默认 openai 模式（Spring AI 2.0）
 * mvn spring-boot:run -Dspring-boot.run.arguments=--kb.llm.mode=mock   # 离线 mock 模式
 * </pre>
 */
@SpringBootApplication
public class KbGovernanceApplication {

    public static void main(String[] args) {
        SpringApplication.run(KbGovernanceApplication.class, args);
    }
}
