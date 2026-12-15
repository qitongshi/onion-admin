package com.onion.permission.domain;

/** 权限标识（跨聚合引用）。 */
public record PermissionId(String value) {
    public PermissionId {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("PermissionId 不能为空");
    }
}
