package com.onion.auth.application;

import com.onion.auth.domain.session.SessionService;
import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.PermissionChangeSignal;

import java.util.UUID;

/**
 * 权限变更消费用例（会话上下文应用层）：消费 ACL 净化后的 PermissionChangeSignal，
 * 将原始用户标识映射为本地 UserId，委托 SessionService 仅重算该用户的活跃会话。
 *
 * 应用层只做标识映射与编排；幂等、事件发布、状态合法性由 SessionState 聚合守护。
 * 不依赖 permission-service，跨上下文隔离由 common-domain 契约 + ACL 保证。
 */
public class RecalculateSessionOnPermissionChangeUseCase {

    private final SessionService sessionService;

    public RecalculateSessionOnPermissionChangeUseCase(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    public void execute(PermissionChangeSignal signal) {
        UserId localUserId = toLocalUserId(signal.rawUserId()); // ACL：原始标识 → 本地值对象
        sessionService.recalculateAll(localUserId, signal.newVersion(), signal.occurredAt());
    }

    private UserId toLocalUserId(String rawUserId) {
        return new UserId(UUID.fromString(rawUserId));
    }
}
