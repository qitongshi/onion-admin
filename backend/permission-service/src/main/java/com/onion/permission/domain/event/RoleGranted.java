package com.onion.permission.domain.event;

import com.onion.common.domain.DomainEvent;
import com.onion.permission.domain.RoleId;
import com.onion.permission.domain.UserId;

import java.time.Instant;

/**
 * 角色已授予用户：携带该用户新权限版本，驱动该用户会话权限版本重算。
 * 载荷只含标识与版本号，不含敏感材料。
 */
public record RoleGranted(UserId userId, RoleId roleId, long newVersion,
                          Instant occurredAt) implements DomainEvent {}
