package com.xd.kbgovernance.util;

import lombok.extern.slf4j.Slf4j;

/**
 * 轻量重试工具：线性退避重试，供 LLM 调用等易失败的外部请求统一复用。
 * <p>
 * 集中管理重试语义（次数、退避、中断处理），避免各调用点散落重复的重试实现。
 */
@Slf4j
public final class RetrySupport {

    private RetrySupport() {
    }

    /** 可重试的调用（允许抛出受检异常）。 */
    @FunctionalInterface
    public interface RetryableCall<T> {
        T call() throws Exception;
    }

    /**
     * 执行带重试的调用：最多 maxAttempts 次，失败后按 baseDelayMs * attempt 线性退避。
     * <p>
     * 全部失败时抛出最后一次的异常（受检异常包装为 IllegalStateException）。
     * 期间若线程被中断，则恢复中断标记并提前结束重试。
     */
    public static <T> T execute(String actionName, int maxAttempts, long baseDelayMs, RetryableCall<T> action) {
        int attempts = Math.max(1, maxAttempts);
        Exception last = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return action.call();
            } catch (Exception e) {
                last = e;
                log.warn("{} 失败（第 {}/{} 次）：{}", actionName, attempt, attempts, e.getMessage());
                if (attempt < attempts) {
                    try {
                        Thread.sleep(baseDelayMs * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        if (last instanceof RuntimeException re) {
            throw re;
        }
        throw new IllegalStateException(actionName + " 重试后仍失败", last);
    }
}
