package com.onion.auth.domain.session;

import com.onion.auth.domain.session.event.PermissionsRecalculated;
import com.onion.auth.domain.session.event.SessionExpired;
import com.onion.auth.domain.session.event.SessionRevoked;
import com.onion.auth.domain.session.event.SessionStarted;
import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.DomainEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** SessionState 聚合行为规格（同源 doc/test-strategy-iam.md：SS-01~SS-06）。 */
@DisplayName("会话聚合")
class SessionStateTest {

    static final Instant T0 = Instant.parse("2026-12-15T11:00:00Z");
    static final Duration TTL = Duration.ofHours(2);
    static final UserId UID = UserId.generate();

    @Test
    @DisplayName("SS-01 薄会话：令牌只含会话标识与用户标识，权限在服务端会话态")
    void thinSessionToken() {
        SessionState session = SessionState.open(UID, 5L, T0, TTL);
        assertThat(session.pullEvents()).singleElement().isInstanceOf(SessionStarted.class);

        AuthToken token = session.issueToken();
        assertThat(token.sessionId()).isEqualTo(session.id());
        assertThat(token.userId()).isEqualTo(UID);
        // 令牌类型只有两个字段 —— 权限不在令牌里
        assertThat(AuthToken.class.getRecordComponents()).hasSize(2);
        assertThat(session.permissionVersion()).isEqualTo(5L);
    }

    @Test
    @DisplayName("SS-02 级联失效：用户停用 → 全部活跃会话 REVOKED")
    void revokeAllOnDisable() {
        SessionState s1 = SessionState.open(UID, 1L, T0, TTL);
        SessionState s2 = SessionState.open(UID, 1L, T0.plusSeconds(10), TTL);
        InMemorySessionRepository repo = new InMemorySessionRepository();
        repo.save(s1); repo.save(s2);
        SessionService service = new SessionService(repo);

        service.revokeAll(UID, T0.plusSeconds(20));

        assertThat(repo.activeSessionsOf(UID)).isEmpty();
        assertThat(s1.status()).isEqualTo(SessionStatus.REVOKED);
        assertThat(s2.status()).isEqualTo(SessionStatus.REVOKED);
        assertThat(s1.pullEvents()).anyMatch(e -> e instanceof SessionRevoked);
        assertThat(s2.pullEvents()).anyMatch(e -> e instanceof SessionRevoked);
    }

    @Test
    @DisplayName("SS-03/04 改密或锁定 → 活跃会话 REVOKED，已撤销会话幂等无事件")
    void revokeOnPasswordChangeAndLock() {
        SessionState session = SessionState.open(UID, 1L, T0, TTL);
        InMemorySessionRepository repo = new InMemorySessionRepository();
        repo.save(session);
        SessionService service = new SessionService(repo);

        service.revokeAll(UID, T0.plusSeconds(1));
        session.pullEvents();
        service.revokeAll(UID, T0.plusSeconds(2)); // 再次触发：幂等

        assertThat(session.status()).isEqualTo(SessionStatus.REVOKED);
        assertThat(session.pullEvents()).isEmpty();
    }

    @Test
    @DisplayName("SS-05 权限版本重算：版本递增 → PermissionsRecalculated；相同版本幂等")
    void recalculateOnVersionBump() {
        SessionState session = SessionState.open(UID, 5L, T0, TTL);
        session.pullEvents();

        session.recalculate(6L, T0.plusSeconds(1));
        assertThat(session.permissionVersion()).isEqualTo(6L);
        List<DomainEvent> events = session.pullEvents();
        assertThat(events).singleElement().isInstanceOf(PermissionsRecalculated.class);

        session.recalculate(6L, T0.plusSeconds(2)); // 幂等
        assertThat(session.pullEvents()).isEmpty();
    }

    @Test
    @DisplayName("SS-06 会话过期：EXPIRED 且不可用于请求复核")
    void expire() {
        SessionState session = SessionState.open(UID, 1L, T0, Duration.ofMinutes(30));
        session.pullEvents();
        Instant afterExpiry = T0.plus(Duration.ofMinutes(30)).plusSeconds(1);

        assertThat(session.isValidAt(afterExpiry)).isFalse();
        assertThat(session.status()).isEqualTo(SessionStatus.EXPIRED);
        assertThat(session.pullEvents()).anyMatch(e -> e instanceof SessionExpired);
    }

    @Test
    @DisplayName("已撤销会话不能重算权限版本")
    void revokedCannotRecalculate() {
        SessionState session = SessionState.open(UID, 1L, T0, TTL);
        session.revoke(T0.plusSeconds(1));
        assertThatThrownBy(() -> session.recalculate(2L, T0.plusSeconds(2)))
                .isInstanceOf(com.onion.common.domain.DomainException.class);
    }
}
