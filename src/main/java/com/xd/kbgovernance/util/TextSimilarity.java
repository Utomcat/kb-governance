package com.xd.kbgovernance.util;

import java.util.HashSet;
import java.util.Set;

/**
 * 中文文本相似度工具：基于字符二元组（bigram）的 Jaccard 相似度。
 * <p>
 * 无需分词依赖，对短文本（FAQ 问题/答案）效果足够好。
 * <p>
 * 为支撑 DuplicateDetector 的大规模两两比对，额外提供三组优化原语：
 * <ul>
 *   <li>{@link #bigramSet(String)}：一次性预计算并复用二元组集合，避免每次比对重复构建</li>
 *   <li>{@link #couldReach(int, int, double)}：用集合大小比值上界先剪枝，跳过必然不达标的对</li>
 *   <li>{@link #jaccard(Set, Set)}：直接对预计算集合求 Jaccard</li>
 * </ul>
 */
public final class TextSimilarity {

    private TextSimilarity() {
    }

    /**
     * 计算两段文本的 Jaccard 相似度（0~1）。空/空白文本视为 0。
     */
    public static double jaccard(String a, String b) {
        return jaccard(bigramSet(a), bigramSet(b));
    }

    /**
     * 对预计算的二元组集合求 Jaccard 相似度（0~1）。任一集合为空时返回 0。
     */
    public static double jaccard(Set<String> sa, Set<String> sb) {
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
     * 上界预判：Jaccard(A,B) ≤ min(|A|,|B|) / max(|A|,|B|)。
     * 若该上界已低于阈值，则精确计算必然不达标，可安全跳过（不会漏掉真阳性）。
     */
    public static boolean couldReach(int sizeA, int sizeB, double threshold) {
        if (sizeA <= 0 || sizeB <= 0) {
            return false;
        }
        int min = Math.min(sizeA, sizeB);
        int max = Math.max(sizeA, sizeB);
        return (double) min / max >= threshold;
    }

    /**
     * 归一化后提取二元组集合；空/空白文本返回空集合。
     */
    public static Set<String> bigramSet(String text) {
        if (text == null || text.isBlank()) {
            return Set.of();
        }
        return bigrams(normalize(text));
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
