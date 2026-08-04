package com.xd.kbgovernance.detector;

import com.xd.kbgovernance.model.BusinessRule;
import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.IssueType;
import com.xd.kbgovernance.model.KbArticle;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 内容缺失/低质量检测器（纯规则）：
 * <ul>
 *   <li>答案为空</li>
 *   <li>答案长度小于 10 字（无法承载有效信息）</li>
 *   <li>答案仅为兜底/推诿话术且无实质指引</li>
 * </ul>
 */
@Component
public final class IncompleteDetector implements IssueDetector {

    private static final int MIN_ANSWER_LENGTH = 10;
    private static final List<String> EVASIVE_PATTERNS = List.of("不知道", "无法回答", "不清楚");

    @Override
    public List<Issue> detect(List<KbArticle> articles, List<BusinessRule> rules) {
        List<Issue> issues = new ArrayList<>();
        for (KbArticle article : articles) {
            if (article.answerBlank()) {
                issues.add(Issue.of(article.id(), article.question(), IssueType.INCOMPLETE,
                        "【答案缺失】该条目答案为空，用户提问将无法获得任何回答",
                        "answer 字段为空字符串", null));
                continue;
            }
            String answer = article.answer().strip();
            if (answer.length() < MIN_ANSWER_LENGTH) {
                issues.add(Issue.of(article.id(), article.question(), IssueType.INCOMPLETE,
                        "【答案过短】答案仅 " + answer.length() + " 字，难以提供有效信息",
                        "答案内容：\"" + answer + "\"", null));
                continue;
            }
            for (String pattern : EVASIVE_PATTERNS) {
                if (answer.contains(pattern) && !answer.contains("联系") && !answer.contains("建议")) {
                    issues.add(Issue.of(article.id(), article.question(), IssueType.INCOMPLETE,
                            "【兜底话术】答案仅为推诿话术，未提供解决路径",
                            "答案内容：\"" + answer + "\"", null));
                    break;
                }
            }
        }
        return issues;
    }

    @Override
    public String name() {
        return "IncompleteDetector（内容缺失检测）";
    }
}
