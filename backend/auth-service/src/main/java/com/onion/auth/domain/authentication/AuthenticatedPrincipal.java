package com.onion.auth.domain.authentication;

import com.onion.auth.domain.user.UserId;
import com.onion.auth.domain.user.UserStatus;

/** 认证主体快照（值对象）：认证成功产出，不携带凭证材料。 */
public record AuthenticatedPrincipal(UserId userId, String username, UserStatus status,
                                     AuthMethod authMethod, java.time.Instant authenticatedAt) {
}
