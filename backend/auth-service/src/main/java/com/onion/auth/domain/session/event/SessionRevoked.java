package com.onion.auth.domain.session.event;

import com.onion.auth.domain.session.SessionId;
import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;

import java.time.Instant;

/** 会话已撤销（用户停用/锁定/改密级联）。 */
public record SessionRevoked(SessionId sessionId, UserId userId, Instant occurredAt) implements DomainEvent {
}
