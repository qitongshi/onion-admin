package com.onion.auth.domain.user;

import com.onion.common.domain.DomainException;

import java.util.regex.Pattern;

/** 邮箱（登录标识之一，可空但填写时全局唯一，可变更换绑）。 */
public record Email(String value) {

    private static final Pattern FORMAT =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    public Email {
        if (value != null && !FORMAT.matcher(value).matches()) {
            throw new DomainException("EMAIL_INVALID", "邮箱格式不正确");
        }
    }
}
