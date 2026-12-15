package com.onion.permission.domain.event;

import com.onion.permission.domain.PermissionId;
import com.onion.permission.domain.RoleKey;
import com.onion.common.domain.DomainEvent;
import java.time.Instant;

public record RolePermissionAssigned(RoleKey roleKey, PermissionId permissionId, Instant occurredAt) implements DomainEvent {}
