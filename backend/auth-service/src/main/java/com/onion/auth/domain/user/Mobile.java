package com.onion.auth.domain.user;

import com.onion.common.domain.DomainException;

import java.util.regex.Pattern;

/** 手机号（登录标识之一，可空但填写时全局唯一，可变更换绑）。 */
public record Mobile(String value) {

    private static final Pattern FORMAT = Pattern.compile("^1\\d{10}$");

    public Mobile {
        if (value != null && !FORMAT.matcher(value).matches()) {
            throw new DomainException("MOBILE_INVALID", "手机号格式不正确");
        }
    }
}
