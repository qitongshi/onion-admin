package com.onion.auth.domain.session.event;

import com.onion.auth.domain.session.SessionId;
import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;

import java.time.Instant;

/** 会话已过期。 */
public record SessionExpired(SessionId sessionId, UserId userId, Instant occurredAt) implements DomainEvent {
}
