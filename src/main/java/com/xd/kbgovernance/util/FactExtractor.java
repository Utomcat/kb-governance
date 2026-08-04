package com.xd.kbgovernance.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 事实抽取工具：从 FAQ 答案文本中抽取结构化事实声明（claims），
 * 供过时检测与矛盾检测共用。
 */
public final class FactExtractor {

    /** 声明键常量 */
    public static final String KEY_NO_REASON_DAYS = "无理由退货天数";
    public static final String KEY_RETURN_FREIGHT = "退货运费承担方";
    public static final String KEY_SHIP_HOURS = "发货时效";
    public static final String KEY_ARRIVAL_DAYS = "到货时效";
    public static final String KEY_COD = "货到付款支持情况";
    public static final String KEY_PAPER_INVOICE = "纸质发票支持情况";
    public static final String KEY_COUPON_STACK = "优惠券叠加使用";
    public static final String KEY_ONLINE_CS_TIME = "在线客服时间";

    private static final Pattern NO_REASON = Pattern.compile("(\\d+)\\s*天无理由");
    private static final Pattern SHIP_HOURS = Pattern.compile("(\\d+)\\s*小时内发货");
    private static final Pattern ARRIVAL = Pattern.compile("(\\d+)\\s*[-~～至]\\s*(\\d+)\\s*天(?:到货|到)");
    private static final List<String> COURIERS = List.of("顺丰", "中通", "韵达", "圆通", "申通", "京东", "邮政");

    private FactExtractor() {
    }

    /**
     * 从答案文本中抽取事实声明。键为声明维度，值为该条目的说法。
     */
    public static Map<String, String> extractClaims(String answer) {
        Map<String, String> claims = new LinkedHashMap<>();
        if (answer == null || answer.isBlank()) {
            return claims;
        }

        Matcher m = NO_REASON.matcher(answer);
        if (m.find()) {
            claims.put(KEY_NO_REASON_DAYS, m.group(1) + "天");
        }

        if (answer.contains("运费")) {
            if (answer.contains("所有退货") && answer.contains("商家承担")) {
                claims.put(KEY_RETURN_FREIGHT, "所有退货运费商家承担");
            } else if (answer.contains("非质量问题") && answer.contains("买家承担")) {
                claims.put(KEY_RETURN_FREIGHT, "非质量问题退货运费买家承担");
            }
        }

        m = SHIP_HOURS.matcher(answer);
        if (m.find()) {
            claims.put(KEY_SHIP_HOURS, m.group(1) + "小时内发货");
        }

        m = ARRIVAL.matcher(answer);
        if (m.find()) {
            claims.put(KEY_ARRIVAL_DAYS, m.group(1) + "-" + m.group(2) + "天到货");
        }

        if (answer.contains("货到付款")) {
            boolean supported = !answer.contains("不支持货到付款") && (answer.contains("支持货到付款") || answer.contains("支持的") || answer.contains("可以"));
            claims.put(KEY_COD, supported ? "支持货到付款" : "不支持货到付款");
        }

        if (answer.contains("纸质发票")) {
            boolean supported = !answer.contains("不支持纸质发票");
            claims.put(KEY_PAPER_INVOICE, supported ? "支持纸质发票" : "不支持纸质发票");
        }

        if (answer.contains("叠加")) {
            boolean stackable = !answer.contains("不叠加");
            claims.put(KEY_COUPON_STACK, stackable ? "优惠券可叠加" : "优惠券不可叠加");
        }

        if (answer.contains("7x24") || answer.contains("7×24") || answer.contains("全天候")) {
            claims.put(KEY_ONLINE_CS_TIME, "7x24全天候");
        }

        return claims;
    }

    /**
     * 抽取答案中出现的快递公司名称。
     */
    public static List<String> extractCouriers(String answer) {
        List<String> found = new ArrayList<>();
        if (answer == null) {
            return found;
        }
        for (String c : COURIERS) {
            if (answer.contains(c)) {
                found.add(c);
            }
        }
        return found;
    }

    /**
     * 抽取"满X减Y"优惠组合。
     */
    public static List<String> extractFullReductions(String text) {
        List<String> result = new ArrayList<>();
        Matcher m = Pattern.compile("满\\s*(\\d+)\\s*减\\s*(\\d+)").matcher(text == null ? "" : text);
        while (m.find()) {
            result.add("满" + m.group(1) + "减" + m.group(2));
        }
        return result;
    }

    /**
     * 抽取会员门槛金额（满X元）与折扣（X折）。
     */
    public static List<String> extractMemberFacts(String text) {
        List<String> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        Matcher m = Pattern.compile("满\\s*(\\d+)\\s*元").matcher(text);
        while (m.find()) {
            result.add("满" + m.group(1) + "元");
        }
        m = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*折").matcher(text);
        while (m.find()) {
            result.add(m.group(1) + "折");
        }
        return result;
    }
}
