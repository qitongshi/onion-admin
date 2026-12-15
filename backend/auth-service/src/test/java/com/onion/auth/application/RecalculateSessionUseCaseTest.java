package com.onion.auth.application;

import com.onion.auth.domain.session.SessionId;
import com.onion.auth.domain.session.SessionService;
import com.onion.auth.domain.session.SessionState;
import com.onion.auth.domain.session.SessionStatus;
import com.onion.auth.domain.session.event.PermissionsRecalculated;
import com.onion.auth.domain.user.UserId;
import com.onion.common.domain.PermissionChangeSignal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 消费端应用用例：消费 ACL 净化后的 PermissionChangeSignal → 仅重算该用户会话。
 * 验证每用户版本粒度下的范围隔离与幂等。
 */
@DisplayName("权限变更消费用例")
class RecalculateSessionUseCaseTest {

    static final Instant T0 = Instant.parse("2026-12-15T15:00:00Z");
    static final Duration TTL = Duration.ofHours(2);

    @Test
    @DisplayName("APP-06 消费信号：ACL 映射后仅重算目标用户会话，快照更新为新版本")
    void recalculateTargetUser() {
        UserId alice = UserId.generate();
        UserId bob = UserId.generate();
        SessionState aliceSession = SessionState.open(alice, 5L, T0, TTL);
        SessionState bobSession = SessionState.open(bob, 5L, T0, TTL);
        InMemorySessions repo = new InMemorySessions();
        repo.save(aliceSession);
        repo.save(bobSession);
        aliceSession.pullEvents();                 // 清空 SessionStarted
        bobSession.pullEvents();
        RecalculateSessionOnPermissionChangeUseCase useCase =
                new RecalculateSessionOnPermissionChangeUseCase(new SessionService(repo));

        useCase.execute(new PermissionChangeSignal(alice.toString(), 6L, T0.plusSeconds(1)));

        assertThat(aliceSession.permissionVersion()).isEqualTo(6L);
        assertThat(bobSession.permissionVersion()).isEqualTo(5L); // 范围隔离：改 alice 不动 bob
        assertThat(aliceSession.pullEvents()).anyMatch(e -> e instanceof PermissionsRecalculated);
        assertThat(bobSession.pullEvents()).isEmpty();
    }

    @Test
    @DisplayName("APP-07 重复投递同一版本：幂等，无额外事件")
    void idempotentSignal() {
        UserId uid = UserId.generate();
        SessionState session = SessionState.open(uid, 5L, T0, TTL);
        InMemorySessions repo = new InMemorySessions();
        repo.save(session);
        RecalculateSessionOnPermissionChangeUseCase useCase =
                new RecalculateSessionOnPermissionChangeUseCase(new SessionService(repo));

        useCase.execute(new PermissionChangeSignal(uid.toString(), 6L, T0.plusSeconds(1)));
        session.pullEvents();
        useCase.execute(new PermissionChangeSignal(uid.toString(), 6L, T0.plusSeconds(2))); // 重复

        assertThat(session.permissionVersion()).isEqualTo(6L);
        assertThat(session.pullEvents()).isEmpty();
    }

    static class InMemorySessions implements com.onion.auth.domain.session.SessionRepository {
        final Map<SessionId, SessionState> store = new HashMap<>();
        public Optional<SessionState> ofId(SessionId id) { return Optional.ofNullable(store.get(id)); }
        public List<SessionState> activeSessionsOf(UserId userId) {
            List<SessionState> out = new ArrayList<>();
            store.values().stream()
                    .filter(s -> s.userId().equals(userId) && s.status() == SessionStatus.ACTIVE)
                    .forEach(out::add);
            return out;
        }
        public void save(SessionState session) { store.put(session.id(), session); }
    }
}
