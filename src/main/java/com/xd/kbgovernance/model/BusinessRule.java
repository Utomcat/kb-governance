package com.xd.kbgovernance.model;

import lombok.Builder;

/**
 * 从业务规则摘要（business_context.md）中解析出的结构化规则。
 *
 * @param topic    规则主题（如"发货时间"、"发票"）
 * @param fact     规则原文事实描述（如"发货时间：下单后24小时内"）
 * @param negative 是否为否定性规则（如"不支持货到付款"）
 */
@Builder
public record BusinessRule(String topic, String fact, boolean negative) {
}
