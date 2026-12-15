package com.onion.permission.domain.event;

import com.onion.permission.domain.MenuId;
import com.onion.common.domain.DomainEvent;
import java.time.Instant;

/** 菜单树结构变更：驱动前端菜单刷新（不改变鉴权口径）。 */
public record MenuTreeChanged(MenuId menuId, Instant occurredAt) implements DomainEvent {}
