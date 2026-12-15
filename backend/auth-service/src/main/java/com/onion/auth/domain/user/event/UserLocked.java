package com.onion.auth.domain.user.event;

import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;

import java.time.Instant;

/** 用户已锁定（连续失败达阈值）。 */
public record UserLocked(UserId userId, Instant lockedUntil, Instant occurredAt) implements DomainEvent {
}
