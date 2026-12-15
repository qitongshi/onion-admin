package com.onion.auth.domain.session;

import com.onion.auth.domain.user.UserId;

/**
 * 薄会话令牌（I-S1）：只携带会话标识与用户标识。
 * 权限一律由服务端会话态下发，令牌不含任何权限信息。
 */
public record AuthToken(SessionId sessionId, UserId userId) {
}
