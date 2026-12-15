package com.onion.auth.domain.authentication;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** 审计测试替身（仅测试用）。 */
class RecordingAudit implements AuthenticationAudit {

    private final List<AuditEntry> entries = new ArrayList<>();

    @Override
    public void append(AuthFailureReason reason, AuthOutcome outcome, Instant occurredAt) {
        entries.add(new AuditEntry(reason, outcome, occurredAt));
    }

    @Override
    public List<AuditEntry> records() {
        return entries;
    }
}
