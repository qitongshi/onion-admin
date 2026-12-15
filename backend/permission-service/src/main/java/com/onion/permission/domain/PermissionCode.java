package com.onion.permission.domain;

import com.onion.common.domain.DomainException;

/** 权限编码（值对象）：资源:操作，全局唯一。 */
public record PermissionCode(String value) {
    public PermissionCode {
        if (value == null || !value.matches("^[a-zA-Z][a-zA-Z0-9_-]*:[a-zA-Z][a-zA-Z0-9_-]*$")) {
            throw new DomainException("PERMISSION_CODE_INVALID", "权限编码格式必须为 资源:操作");
        }
    }
}
