package com.onion.common.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 聚合根基座：负责收集本聚合内产生的领域事件。
 * 业务校验与状态流转写在子类聚合内部，不外放至应用服务。
 */
public abstract class AggregateRoot {

    private final List<DomainEvent> events = new ArrayList<>();

    protected void record(DomainEvent event) {
        events.add(event);
    }

    /** 取走并清空事件（由应用层在保存后发布）。 */
    public List<DomainEvent> pullEvents() {
        List<DomainEvent> snapshot = Collections.unmodifiableList(new ArrayList<>(events));
        events.clear();
        return snapshot;
    }
}
