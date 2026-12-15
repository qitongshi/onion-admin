package com.onion.auth.domain.user.event;

import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;

import java.time.Instant;

/** 用户已重新启用（停用可逆）。 */
public record UserEnabled(UserId userId, Instant occurredAt) implements DomainEvent {
}
