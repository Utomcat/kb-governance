package com.xd.kbgovernance.parser;

import com.xd.kbgovernance.model.BusinessRule;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 业务规则摘要解析器：将 business_context.md 解析为结构化规则列表。
 * <p>
 * 解析策略：以 "## " 开头的行作为主题（topic），其下的 "- " 列表项作为事实（fact）；
 * 含"不支持/不可/没有/暂不"等否定词的规则标记为否定性规则。
 */
@Component
public class BusinessContextParser {

    private static final List<String> NEGATIVE_MARKERS = List.of("不支持", "不可", "没有", "暂不", "不叠加");

    public List<BusinessRule> parse(Path markdownFile) throws IOException {
        if (!Files.exists(markdownFile)) {
            throw new IOException("业务规则文件不存在: " + markdownFile.toAbsolutePath());
        }
        List<String> lines = Files.readAllLines(markdownFile, StandardCharsets.UTF_8);
        List<BusinessRule> rules = new ArrayList<>();
        String currentTopic = "通用";
        for (String raw : lines) {
            String line = raw.strip();
            if (line.startsWith("## ")) {
                currentTopic = line.substring(3).strip();
            } else if (line.startsWith("- ")) {
                String fact = line.substring(2).strip();
                if (!fact.isEmpty()) {
                    rules.add(new BusinessRule(currentTopic, fact, isNegative(fact)));
                }
            }
        }
        return rules;
    }

    private boolean isNegative(String fact) {
        return NEGATIVE_MARKERS.stream().anyMatch(fact::contains);
    }
}
