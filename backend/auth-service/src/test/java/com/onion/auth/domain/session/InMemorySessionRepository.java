package com.onion.auth.domain.session;

import com.onion.auth.domain.user.UserId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 内存会话仓储（测试替身）：SessionRepository 的领域契约实现，仅用于测试。
 * 生产实现放 infrastructure 层。
 */
class InMemorySessionRepository implements SessionRepository {

    private final Map<SessionId, SessionState> store = new LinkedHashMap<>();

    @Override
    public Optional<SessionState> ofId(SessionId id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<SessionState> activeSessionsOf(UserId userId) {
        return store.values().stream()
                .filter(s -> s.userId().equals(userId) && s.status() == SessionStatus.ACTIVE)
                .toList();
    }

    @Override
    public void save(SessionState session) {
        store.put(session.id(), session);
    }
}
