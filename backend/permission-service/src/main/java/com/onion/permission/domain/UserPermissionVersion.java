package com.onion.permission.domain;

/**
 * 用户权限版本（值对象，不可变）：每用户一份的权威版本号，归属 RBAC 上下文。
 *
 * 语义（同源 doc/unified-language.md / domain-model-iam.md I-A5）：
 * - 初始值为 1；授权每次有效变更严格 +1；
 * - 幂等变更不递增；版本号只增不减；
 * - 该值经 ACL 映射为会话侧 long 快照，驱动会话重算（撤销零延迟）。
 */
public record UserPermissionVersion(long value) {

    public static final long INITIAL_VALUE = 1L;

    public UserPermissionVersion {
        if (value < INITIAL_VALUE) {
            throw new IllegalArgumentException("UserPermissionVersion 不能小于 " + INITIAL_VALUE);
        }
    }

    public static UserPermissionVersion initial() {
        return new UserPermissionVersion(INITIAL_VALUE);
    }

    /** 严格 +1，返回新实例（值对象不可变）。 */
    public UserPermissionVersion next() {
        return new UserPermissionVersion(value + 1);
    }
}
