package com.onion.org.domain.event;

import com.onion.org.domain.OrgId;
import com.onion.common.domain.DomainEvent;
import java.time.Instant;
public record OrgDisabled(OrgId orgId, Instant occurredAt) implements DomainEvent {}
