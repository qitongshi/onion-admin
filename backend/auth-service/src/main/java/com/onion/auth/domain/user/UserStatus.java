package com.onion.auth.domain.user;

/** 账户状态（枚举值对象）：管理员创建即 ACTIVE；无激活环节。 */
public enum UserStatus {
    ACTIVE,
    LOCKED,
    DISABLED
}
