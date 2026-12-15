package com.onion.common.domain;

import java.time.Instant;

/**
 * 领域事件：聚合内发生的、对其他上下文有业务意义的事实。
 * 以过去式命名；载荷只携带标识，禁止携带敏感材料（如密码哈希）。
 */
public interface DomainEvent {

    Instant occurredAt();
}
