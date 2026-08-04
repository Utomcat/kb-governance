package com.xd.kbgovernance.model;

import lombok.Builder;

/**
 * 针对问题条目的治理建议。
 *
 * @param action         治理动作：修改 / 合并 / 删除 / 新增 / 补全
 * @param detail         具体建议说明
 * @param suggestedAnswer 建议改写后的参考答案，可为 null
 */
@Builder
public record Recommendation(String action, String detail, String suggestedAnswer) {

    public static Recommendation of(String action, String detail) {
        return new Recommendation(action, detail, null);
    }
}
