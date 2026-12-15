package com.onion.permission.domain.event;

import com.onion.common.domain.DomainEvent;
import com.onion.permission.domain.RoleId;
import com.onion.permission.domain.UserId;

import java.time.Instant;

/**
 * 角色已从用户撤销：携带该用户新权限版本，驱动该用户会话权限版本重算（撤销零延迟）。
 */
public record RoleRevoked(UserId userId, RoleId roleId, long newVersion,
                          Instant occurredAt) implements DomainEvent {}
