package com.xd.kbgovernance.util;

import java.util.HashSet;
import java.util.Set;

/**
 * 中文文本相似度工具：基于字符二元组（bigram）的 Jaccard 相似度。
 * <p>
 * 无需分词依赖，对短文本（FAQ 问题/答案）效果足够好。
 */
public final class TextSimilarity {

    private TextSimilarity() {
    }

    /**
     * 计算两段文本的 Jaccard 相似度（0~1）。
     */
    public static double jaccard(String a, String b) {
        if (a == null || b == null || a.isBlank() || b.isBlank()) {
            return 0.0;
        }
        Set<String> sa = bigrams(normalize(a));
        Set<String> sb = bigrams(normalize(b));
        if (sa.isEmpty() || sb.isEmpty()) {
            return 0.0;
        }
        Set<String> inter = new HashSet<>(sa);
        inter.retainAll(sb);
        Set<String> union = new HashSet<>(sa);
        union.addAll(sb);
        return (double) inter.size() / union.size();
    }

    /**
     * 归一化：去掉标点与空白。
     */
    public static String normalize(String text) {
        return text.replaceAll("[\\s\\p{Punct}？?！!。，,、：:；;“”\"'（）()【】\\[\\]-]", "");
    }

    private static Set<String> bigrams(String text) {
        Set<String> set = new HashSet<>();
        if (text.length() == 1) {
            set.add(text);
            return set;
        }
        for (int i = 0; i < text.length() - 1; i++) {
            set.add(text.substring(i, i + 2));
        }
        return set;
    }
}
