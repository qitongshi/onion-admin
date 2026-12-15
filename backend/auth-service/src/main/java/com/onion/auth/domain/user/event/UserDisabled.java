package com.onion.auth.domain.user.event;

import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;

import java.time.Instant;

/** 用户已停用：级联会话失效由消费方处理。 */
public record UserDisabled(UserId userId, Instant occurredAt) implements DomainEvent {
}
