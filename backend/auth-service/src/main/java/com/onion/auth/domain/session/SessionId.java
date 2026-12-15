package com.onion.auth.domain.session;

import java.util.UUID;

/** 会话标识（值对象，不可变）。 */
public record SessionId(UUID value) {
    public SessionId {
        if (value == null) throw new IllegalArgumentException("SessionId 不能为空");
    }
    public static SessionId generate() { return new SessionId(UUID.randomUUID()); }
    @Override public String toString() { return value.toString(); }
}
