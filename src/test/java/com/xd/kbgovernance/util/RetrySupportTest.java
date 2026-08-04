package com.xd.kbgovernance.util;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RetrySupportTest {

    @Test
    void returnsImmediatelyOnFirstSuccess() {
        AtomicInteger calls = new AtomicInteger();
        String result = RetrySupport.execute("测试调用", 3, 1, () -> {
            calls.incrementAndGet();
            return "ok";
        });
        assertThat(result).isEqualTo("ok");
        assertThat(calls).hasValue(1);
    }

    @Test
    void retriesUntilSuccess() {
        AtomicInteger calls = new AtomicInteger();
        String result = RetrySupport.execute("测试调用", 3, 1, () -> {
            if (calls.incrementAndGet() < 3) {
                throw new IllegalStateException("临时失败");
            }
            return "ok";
        });
        assertThat(result).isEqualTo("ok");
        assertThat(calls).hasValue(3);
    }

    @Test
    void throwsLastExceptionAfterAllAttemptsFail() {
        AtomicInteger calls = new AtomicInteger();
        assertThatThrownBy(() -> RetrySupport.execute("测试调用", 2, 1, () -> {
            calls.incrementAndGet();
            throw new IllegalStateException("第 " + calls.get() + " 次失败");
        }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("第 2 次失败");
        assertThat(calls).hasValue(2);
    }

    @Test
    void wrapsCheckedExceptionIntoIllegalStateException() {
        assertThatThrownBy(() -> RetrySupport.execute("测试调用", 1, 1, () -> {
            throw new IOException("网络异常");
        }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("重试后仍失败")
                .hasCauseInstanceOf(IOException.class);
    }

    @Test
    void treatsNonPositiveAttemptsAsOne() {
        AtomicInteger calls = new AtomicInteger();
        assertThatThrownBy(() -> RetrySupport.execute("测试调用", 0, 1, () -> {
            calls.incrementAndGet();
            throw new IllegalStateException("失败");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(calls).hasValue(1);
    }

    @Test
    void stopsRetryingWhenInterruptedAndRestoresFlag() {
        AtomicInteger calls = new AtomicInteger();
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> RetrySupport.execute("测试调用", 5, 1, () -> {
                calls.incrementAndGet();
                throw new IllegalStateException("失败");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(calls).hasValue(1);
        } finally {
            // Thread.interrupted() 断言中断标记已被恢复，同时清除标记避免影响其他用例
            assertThat(Thread.interrupted()).isTrue();
        }
    }
}
