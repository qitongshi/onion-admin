package com.onion.auth.domain.user;

import java.time.Duration;

/**
 * 锁定策略（统一语言：Lockout）：连续失败阈值与锁定时长，可配置。
 */
public record LockoutPolicy(int maxFailures, Duration lockDuration) {

    public static final LockoutPolicy DEFAULT = new LockoutPolicy(5, Duration.ofMinutes(30));

    public LockoutPolicy {
        if (maxFailures < 1) {
            throw new IllegalArgumentException("maxFailures 必须 >= 1");
        }
        if (lockDuration == null || lockDuration.isNegative() || lockDuration.isZero()) {
            throw new IllegalArgumentException("lockDuration 必须为正时长");
        }
    }
}
