package com.onion.auth.domain.session.event;

import com.onion.auth.domain.session.SessionId;
import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;

import java.time.Instant;

/** 会话权限版本已重算（授权变更驱动，撤销零延迟）。 */
public record PermissionsRecalculated(SessionId sessionId, UserId userId, long newVersion,
                                      Instant occurredAt) implements DomainEvent {
}
