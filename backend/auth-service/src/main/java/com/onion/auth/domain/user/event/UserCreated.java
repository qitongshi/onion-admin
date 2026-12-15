package com.onion.auth.domain.user.event;

import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;

import java.time.Instant;

/** 用户已创建（载荷只携带标识，不含凭证/敏感材料）。 */
public record UserCreated(UserId userId, Instant occurredAt) implements DomainEvent {
}
