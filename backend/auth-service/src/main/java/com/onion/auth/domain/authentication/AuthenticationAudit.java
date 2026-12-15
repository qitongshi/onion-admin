package com.onion.auth.domain.authentication;

import java.time.Instant;

/** 认证审计端口（领域接口，infrastructure 实现；测试可提供替身）。 */
public interface AuthenticationAudit {

    void append(AuthFailureReason reason, AuthOutcome outcome, Instant occurredAt);

    /** 仅测试替身需要：读取记录用于断言。生产实现可抛出 UnsupportedOperationException。 */
    default java.util.List<AuditEntry> records() {
        throw new UnsupportedOperationException();
    }

    record AuditEntry(AuthFailureReason reason, AuthOutcome outcome, Instant occurredAt) {
    }
}
