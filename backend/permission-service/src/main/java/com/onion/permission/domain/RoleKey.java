package com.onion.permission.domain;

import com.onion.common.domain.DomainException;

/** 角色编码（值对象，全局唯一、创建后不可变）。 */
public record RoleKey(String value) {
    public RoleKey {
        if (value == null || value.isBlank()) {
            throw new DomainException("ROLE_KEY_INVALID", "角色编码不能为空");
        }
        if (value.length() < 2 || value.length() > 50) {
            throw new DomainException("ROLE_KEY_INVALID", "角色编码长度必须在 2-50 之间");
        }
    }
}
