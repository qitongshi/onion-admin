package com.onion.permission.domain.event;

import com.onion.permission.domain.RoleKey;
import com.onion.common.domain.DomainEvent;
import java.time.Instant;

public record RoleEnabled(RoleKey roleKey, Instant occurredAt) implements DomainEvent {}
