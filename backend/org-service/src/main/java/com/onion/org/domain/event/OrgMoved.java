package com.onion.org.domain.event;

import com.onion.org.domain.OrgId;
import com.onion.org.domain.OrgPath;
import com.onion.common.domain.DomainEvent;
import java.time.Instant;
public record OrgMoved(OrgId orgId, OrgPath newPath, Instant occurredAt) implements DomainEvent {}
