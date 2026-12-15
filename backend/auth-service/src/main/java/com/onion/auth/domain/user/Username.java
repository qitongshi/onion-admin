package com.onion.auth.domain.user;

import com.onion.common.domain.DomainException;

/** 用户名（登录标识之一，全局唯一、创建后不可变、展示前脱敏）。 */
public record Username(String value) {

    private static final int MIN = 3;
    private static final int MAX = 50;

    public Username {
        if (value == null || value.isBlank()) {
            throw new DomainException("USERNAME_INVALID", "用户名不能为空");
        }
        if (value.length() < MIN || value.length() > MAX) {
            throw new DomainException("USERNAME_INVALID", "用户名长度必须在 %d-%d 之间".formatted(MIN, MAX));
        }
    }

    /** 展示脱敏：保留首字符，其余以 * 遮蔽。 */
    public String masked() {
        return value.charAt(0) + "*".repeat(value.length() - 1);
    }
}
