package com.onion.permission.domain.event;

import com.onion.permission.domain.PermissionCode;
import com.onion.common.domain.DomainEvent;
import java.time.Instant;

public record PermissionDisabled(PermissionCode code, Instant occurredAt) implements DomainEvent {}
