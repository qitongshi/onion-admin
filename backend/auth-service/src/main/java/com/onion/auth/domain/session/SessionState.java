package com.onion.auth.domain.session;

import com.onion.auth.domain.session.event.PermissionsRecalculated;
import com.onion.auth.domain.session.event.SessionExpired;
import com.onion.auth.domain.session.event.SessionRevoked;
import com.onion.auth.domain.session.event.SessionStarted;
import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.AggregateRoot;
import com.onion.common.domain.DomainException;

import java.time.Duration;
import java.time.Instant;

/**
 * 会话聚合根（用户与会话上下文）。
 *
 * 不变量（同源 doc/domain-model-iam.md）：
 * I-S1 薄会话：令牌只含 SessionId + UserId
 * I-S2 级联失效：用户停用/锁定/改密 → 活跃会话 REVOKED
 * I-S3 服务端复核：每请求检查会话态与权限版本，撤销零延迟
 */
public class SessionState extends AggregateRoot {

    private final SessionId id;
    private final UserId userId;
    private final Instant issuedAt;
    private final Instant expiresAt;
    private SessionStatus status;
    private long permissionVersion;

    private SessionState(SessionId id, UserId userId, long permissionVersion,
                         Instant issuedAt, Instant expiresAt, SessionStatus status) {
        this.id = id;
        this.userId = userId;
        this.permissionVersion = permissionVersion;
        this.issuedAt = issuedAt;
        this.expiresAt = expiresAt;
        this.status = status;
    }

    /** 认证成功后开立会话（I-S3 权限版本快照）。 */
    public static SessionState open(UserId userId, long permissionVersion, Instant now, Duration ttl) {
        SessionState s = new SessionState(SessionId.generate(), userId, permissionVersion,
                now, now.plus(ttl), SessionStatus.ACTIVE);
        s.record(new SessionStarted(s.id, userId, now));
        return s;
    }

    /** I-S1 薄令牌：只含会话标识与用户标识。 */
    public AuthToken issueToken() {
        requireStatus(SessionStatus.ACTIVE, "仅活跃会话可签发令牌");
        return new AuthToken(id, userId);
    }

    /** I-S2 级联失效：幂等——已撤销/过期会话不再发事件。 */
    public void revoke(Instant now) {
        if (status != SessionStatus.ACTIVE) {
            return;
        }
        this.status = SessionStatus.REVOKED;
        record(new SessionRevoked(id, userId, now));
    }

    /** 过期：幂等。 */
    public void expire(Instant now) {
        if (status != SessionStatus.ACTIVE) {
            return;
        }
        this.status = SessionStatus.EXPIRED;
        record(new SessionExpired(id, userId, now));
    }

    /** I-S3 权限版本重算：版本递增驱动；相同版本幂等不递增不发事件。 */
    public void recalculate(long newVersion, Instant now) {
        requireStatus(SessionStatus.ACTIVE, "已撤销/过期会话不能重算权限版本");
        if (this.permissionVersion == newVersion) {
            return;
        }
        this.permissionVersion = newVersion;
        record(new PermissionsRecalculated(id, userId, newVersion, now));
    }

    /** 每请求服务端复核（I-S3）：ACTIVE 且未过期；惰性触发 EXPIRED。 */
    public boolean isValidAt(Instant now) {
        if (status == SessionStatus.ACTIVE && !now.isBefore(expiresAt)) {
            expire(now);
        }
        return status == SessionStatus.ACTIVE;
    }

    private void requireStatus(SessionStatus expected, String message) {
        if (this.status != expected) {
            throw new DomainException("ILLEGAL_SESSION_STATUS",
                    "%s（当前 %s，期望 %s）".formatted(message, status, expected));
        }
    }

    public SessionId id() { return id; }
    public UserId userId() { return userId; }
    public SessionStatus status() { return status; }
    public long permissionVersion() { return permissionVersion; }
    public Instant issuedAt() { return issuedAt; }
    public Instant expiresAt() { return expiresAt; }
}
