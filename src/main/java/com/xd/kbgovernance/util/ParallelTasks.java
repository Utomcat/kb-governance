package com.xd.kbgovernance.util;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.Function;

/**
 * 并行任务执行工具：虚拟线程池 + Semaphore 限流。
 * <p>
 * 用于并行化 LLM 调用等 I/O 密集任务；结果顺序与输入顺序一致。
 * 任务内部的异常应由 task 函数自行捕获处理（返回兜底值），
 * 未捕获的运行时异常将向外抛出。
 */
public final class ParallelTasks {

    private ParallelTasks() {
    }

    /**
     * 并行映射：对每个元素执行 task，并发度不超过 concurrency。
     *
     * @param items       输入列表
     * @param task        单元素处理函数
     * @param concurrency 最大并发数（&lt;1 时按 1 处理）
     * @return 与输入顺序一致的结果列表
     */
    public static <T, R> List<R> map(List<T> items, Function<T, R> task, int concurrency) {
        if (items.isEmpty()) {
            return List.of();
        }
        Semaphore semaphore = new Semaphore(Math.max(1, concurrency));
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<R>> futures = new ArrayList<>(items.size());
            for (T item : items) {
                futures.add(executor.submit(() -> {
                    semaphore.acquire();
                    try {
                        return task.apply(item);
                    } finally {
                        semaphore.release();
                    }
                }));
            }
            List<R> results = new ArrayList<>(futures.size());
            for (Future<R> future : futures) {
                results.add(future.get());
            }
            return results;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("并行任务被中断", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException("并行任务执行失败", cause);
        }
    }

    /** 将列表按 batchSize 分批（batchSize&lt;1 时按 1 处理） */
    public static <T> List<List<T>> partition(List<T> items, int batchSize) {
        int size = Math.max(1, batchSize);
        List<List<T>> batches = new ArrayList<>();
        for (int i = 0; i < items.size(); i += size) {
            batches.add(items.subList(i, Math.min(i + size, items.size())));
        }
        return batches;
    }
}
