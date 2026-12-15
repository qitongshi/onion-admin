package com.onion.common.domain;

import java.time.Instant;

/**
 * 权限变更信号（跨上下文契约）：由 ACL 将 RBAC 侧的 RoleGranted/RoleRevoked
 * 净化为会话上下文可消费的事实——只含原始用户标识与该用户权威版本号。
 *
 * 放在 common-domain，使会话上下文无需依赖 permission-service 即可消费。
 */
public record PermissionChangeSignal(String rawUserId, long newVersion, Instant occurredAt) implements DomainEvent {

    public PermissionChangeSignal {
        if (rawUserId == null || rawUserId.isBlank()) {
            throw new IllegalArgumentException("rawUserId 不能为空");
        }
    }

    @Override
    public Instant occurredAt() {
        return occurredAt;
    }
}
