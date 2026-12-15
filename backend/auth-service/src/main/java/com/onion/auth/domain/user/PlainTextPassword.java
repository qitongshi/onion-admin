package com.onion.auth.domain.user;

/** 明文密码（瞬时值对象）：仅存在于调用栈内，不落任何字段/存储/日志。 */
public record PlainTextPassword(String value) {

    public PlainTextPassword {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("密码不能为空");
        }
    }
}
