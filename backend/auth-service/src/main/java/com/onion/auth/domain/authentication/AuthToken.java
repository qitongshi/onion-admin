package com.onion.auth.domain.authentication;

import com.onion.auth.domain.session.SessionId;
import com.onion.auth.domain.user.UserId;

/** 对外令牌视图（薄会话）：会话标识 + 用户标识，不含权限。 */
public record AuthToken(SessionId sessionId, UserId userId) {
}
