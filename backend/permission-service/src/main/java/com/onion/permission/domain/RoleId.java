package com.onion.permission.domain;

/** 角色标识（跨聚合引用）。 */
public record RoleId(String value) {
    public RoleId {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("RoleId 不能为空");
    }
}
