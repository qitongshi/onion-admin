package com.onion.common.domain;

import java.util.List;

/** 领域事件发布端口（领域层定义，基础设施层实现：消息总线 / 进程内事件）。 */
public interface DomainEventPublisher {

    /** 发布聚合收集的一批领域事件。 */
    void publishAll(List<DomainEvent> events);
}
