package com.onion.auth.domain.authentication;

import com.onion.auth.domain.user.User;
import com.onion.auth.domain.user.UserId;
import com.onion.auth.domain.user.event.UserDisabled;
import com.onion.auth.domain.session.SessionState;
import com.onion.auth.domain.session.SessionStatus;
import com.onion.auth.domain.session.SessionService;
import com.onion.auth.domain.session.event.PermissionsRecalculated;
import com.onion.auth.domain.user.event.PasswordChanged;
import com.onion.common.domain.DomainEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 跨上下文事件契约测试（CC-01、CC-02）：
 * 事件载荷完整性 + 下游消费幂等。
 */
@DisplayName("跨上下文事件契约")
class EventContractTest {

    static final Instant T0 = Instant.parse("2026-12-15T13:00:00Z");

    @Test
    @DisplayName("CC-01 UserDisabled 事件字段完整，不含敏感信息")
    void CC01_eventPayload() {
        User user = User.create(
                new com.onion.auth.domain.user.Username("qitong"),
                null, null,
                new com.onion.auth.domain.user.PlainTextPassword("Abcd1234!x"),
                new com.onion.auth.domain.user.CredentialHasher() {
                    public com.onion.auth.domain.user.PasswordCredential hash(
                            com.onion.auth.domain.user.PlainTextPassword raw, Instant now) {
                        return new com.onion.auth.domain.user.PasswordCredential("h", "s", "F", now, null);
                    }
                    public boolean matches(com.onion.auth.domain.user.PlainTextPassword raw,
                                           com.onion.auth.domain.user.PasswordCredential c) { return false; }
                }, T0);
        user.pullEvents();
        user.disable(T0);

        List<DomainEvent> events = user.pullEvents();
        assertThat(events).singleElement().isInstanceOf(UserDisabled.class);
        UserDisabled event = (UserDisabled) events.get(0);
        assertThat(event.userId()).isEqualTo(user.id());
        assertThat(event.occurredAt()).isEqualTo(T0);
        // 载荷只含标识与时间，不含凭证/密码哈希
        String payload = event.toString();
        assertThat(payload).doesNotContain("hash").doesNotContain("password");
    }

    @Test
    @DisplayName("CC-02 会话级联消费幂等：重复 revokeAll 不报错、无额外事件")
    void CC02_idempotentConsumption() {
        UserId uid = UserId.generate();
        SessionState session = SessionState.open(uid, 5L, T0, java.time.Duration.ofHours(2));
        StubSessionRepo repo = new StubSessionRepo(session);
        SessionService service = new SessionService(repo);

        service.revokeAll(uid, T0.plusSeconds(1));           // 第一次消费 UserDisabled
        session.pullEvents();
        service.revokeAll(uid, T0.plusSeconds(2));           // 重复投递：幂等
        assertThat(session.status()).isEqualTo(SessionStatus.REVOKED);
        assertThat(session.pullEvents()).isEmpty();
    }

    /**
     * ACL 契约：权限上下文的 RoleGranted/RoleRevoked 经消息层投递时，只携带
     * 原始用户标识与权威权限版本号；会话上下文用防腐层映射为本地 UserId，
     * 不形成对 permission-service 的编译依赖。
     */
    record RoleChangeNotice(String userIdRaw, long permissionVersion, Instant occurredAt, String changeType) {
        UserId toLocalUserId() { return new UserId(UUID.fromString(userIdRaw)); }
    }

    @Test
    @DisplayName("CC-03 RoleGranted/RoleRevoked → 权限版本递增 → SessionState 重算链路完整")
    void CC03_grantRevokeToSessionRecalculation() {
        UserId uid = UserId.generate();
        String rawId = uid.toString();                       // 跨上下文只传标识
        SessionState session = SessionState.open(uid, 5L, T0, Duration.ofHours(2));
        StubSessionRepo repo = new StubSessionRepo(session);
        SessionService service = new SessionService(repo);
        session.pullEvents();                                // 清空 SessionStarted

        // ① RBAC 授予角色：权威版本 5→6，投递 RoleGranted 契约
        RoleChangeNotice granted = new RoleChangeNotice(rawId, 6L, T0.plusSeconds(1), "GRANTED");
        service.recalculateAll(granted.toLocalUserId(), granted.permissionVersion(), granted.occurredAt());
        assertThat(session.permissionVersion()).isEqualTo(6L);
        assertThat(session.pullEvents()).singleElement().isInstanceOf(PermissionsRecalculated.class);

        // ② RBAC 撤销角色：版本 6→7，投递 RoleRevoked 契约
        RoleChangeNotice revoked = new RoleChangeNotice(rawId, 7L, T0.plusSeconds(2), "REVOKED");
        service.recalculateAll(revoked.toLocalUserId(), revoked.permissionVersion(), revoked.occurredAt());
        assertThat(session.permissionVersion()).isEqualTo(7L);
        assertThat(session.pullEvents()).singleElement().isInstanceOf(PermissionsRecalculated.class);

        // ③ 重复投递同一版本：幂等无额外事件；会话版本已是权威值 → 撤销零延迟
        service.recalculateAll(revoked.toLocalUserId(), 7L, T0.plusSeconds(3));
        assertThat(session.permissionVersion()).isEqualTo(7L);
        assertThat(session.pullEvents()).isEmpty();

        // ④ 链路终点：会话权限版本 == RBAC 权威版本，且会话复核仍有效
        assertThat(session.isValidAt(T0.plusSeconds(4))).isTrue();
        assertThat(session.permissionVersion()).isEqualTo(revoked.permissionVersion());
    }

    static class StubSessionRepo implements com.onion.auth.domain.session.SessionRepository {
        final SessionState session;
        StubSessionRepo(SessionState session) { this.session = session; }
        public java.util.Optional<SessionState> ofId(com.onion.auth.domain.session.SessionId id) {
            return java.util.Optional.of(session);
        }
        public List<SessionState> activeSessionsOf(UserId userId) {
            return session.status() == SessionStatus.ACTIVE ? List.of(session) : List.of();
        }
        public void save(SessionState s) { }
    }
}
