package com.onion.auth.domain.user.event;

import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;

import java.time.Instant;

/** 密码已变更：消费方应强制该用户其他活跃会话下线。载荷不含任何凭证材料。 */
public record PasswordChanged(UserId userId, Instant occurredAt) implements DomainEvent {
}
