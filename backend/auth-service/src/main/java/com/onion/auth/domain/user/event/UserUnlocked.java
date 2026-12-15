package com.onion.auth.domain.user.event;

import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;

import java.time.Instant;

/** 用户已解锁（到期自动恢复或管理员提前解锁）。 */
public record UserUnlocked(UserId userId, Instant occurredAt) implements DomainEvent {
}
