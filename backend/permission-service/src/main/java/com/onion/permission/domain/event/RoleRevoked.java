package com.onion.permission.domain.event;

import com.onion.permission.domain.RoleId;

import com.onion.common.domain.DomainEvent;
import com.onion.permission.domain.UserId;
import java.time.Instant;

/** 角色已从用户撤销：驱动会话权限版本重算（撤销零延迟）。 */
public record RoleRevoked(UserId userId, RoleId roleId, Instant occurredAt) implements DomainEvent {}
