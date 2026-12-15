package com.onion.auth.domain.session;

import com.onion.auth.domain.user.UserId;

import java.util.List;
import java.util.Optional;

/** 会话仓储接口（domain 层定义，infrastructure 实现）。 */
public interface SessionRepository {
    Optional<SessionState> ofId(SessionId id);
    List<SessionState> activeSessionsOf(UserId userId);
    void save(SessionState session);
}
