package com.onion.org.domain.event;

import com.onion.org.domain.OrgId;
import com.onion.common.domain.DomainEvent;
import java.time.Instant;
/** 组织树结构变更：驱动数据范围快照失效。 */
public record OrgTreeChanged(OrgId rootMoved, Instant occurredAt) implements DomainEvent {}
