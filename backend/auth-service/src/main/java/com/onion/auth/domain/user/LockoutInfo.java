package com.onion.auth.domain.user;

import java.time.Instant;

/**
 * 锁定信息（值对象语义）：失败计数与锁定截止时间。
 * 聚合内字段持有，转换生成新实例。
 */
public record LockoutInfo(int failureCount, Instant lockedUntil) {

    public static final LockoutInfo ZERO = new LockoutInfo(0, null);

    public LockoutInfo onFailure() {
        return new LockoutInfo(failureCount + 1, lockedUntil);
    }

    public LockoutInfo locked(Instant until) {
        return new LockoutInfo(failureCount, until);
    }

    public LockoutInfo reset() {
        return ZERO;
    }

    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }
}
