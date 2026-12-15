package com.onion.auth.domain.session;

import com.onion.auth.domain.user.UserId;

import java.time.Instant;

/**
 * 会话领域服务（用户与会话上下文）：级联失效与权限版本重算。
 *
 * 领域服务只负责编排聚合与仓储，不重复聚合内的业务规则：
 * 幂等、事件、状态合法性由 SessionState 聚合自身守护。
 */
public class SessionService {

    private final SessionRepository repository;

    public SessionService(SessionRepository repository) {
        this.repository = repository;
    }

    /**
     * I-S2：用户停用 / 锁定 / 改密 → 该用户全部活跃会话立即失效。
     * 由应用层在消费 UserDisabled / UserLocked / PasswordChanged 事件后调用。
     */
    public void revokeAll(UserId userId, Instant now) {
        for (SessionState session : repository.activeSessionsOf(userId)) {
            session.revoke(now);
            repository.save(session);
        }
    }

    /**
     * I-S3：授权变更（权限版本递增）→ 会话态重算，撤销零延迟。
     */
    public void recalculateAll(UserId userId, long newVersion, Instant now) {
        for (SessionState session : repository.activeSessionsOf(userId)) {
            session.recalculate(newVersion, now);
            repository.save(session);
        }
    }
}
