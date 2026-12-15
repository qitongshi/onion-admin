package com.onion.permission.domain;

import com.onion.common.domain.AggregateRoot;
import com.onion.common.domain.DomainException;
import com.onion.permission.domain.event.RoleGranted;
import com.onion.permission.domain.event.RoleRevoked;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 授权聚合根（权限与 RBAC 上下文）：用户↔角色绑定。
 *
 * 不变量（同源 doc/domain-model-iam.md）：
 * I-A1 RoleId 集合去重（重复授予幂等拒绝）
 * I-A2 仅允许授予 ENABLED 状态角色
 * I-A3 撤销未授予的角色 → 领域异常
 * I-A4 授予/撤销发布携带新版本的 RoleGranted/RoleRevoked 事件（仅驱动该用户会话重算）
 * I-A5 UserPermissionVersion 与授权变更同聚合原子递增；幂等变更不递增
 */
public class RoleAssignment extends AggregateRoot {

    private final UserId userId;
    private final Map<RoleId, Instant> roles = new LinkedHashMap<>();
    private UserPermissionVersion version = UserPermissionVersion.initial();

    private RoleAssignment(UserId userId) {
        this.userId = userId;
    }

    /** 聚合自然键：一个用户一份授予记录。 */
    public static RoleAssignment forUser(UserId userId) {
        return new RoleAssignment(userId);
    }

    /** I-A1/I-A2/I-A4：去重、仅 ENABLED 角色、发布事件。 */
    public void grant(RoleId roleId, Instant now, String grantedBy) {
        grant(roleId, now, grantedBy, true);
    }

    public void grant(RoleId roleId, Instant now, String grantedBy, boolean roleEnabled) {
        if (!roleEnabled) {
            throw new DomainException("ROLE_NOT_ENABLED", "仅 ENABLED 状态角色可被授予");
        }
        if (roles.containsKey(roleId)) {
            return; // I-A1 幂等
        }
        roles.put(roleId, now);
        version = version.next(); // I-A5：与授权变更同一聚合内原子递增
        record(new RoleGranted(userId, roleId, version.value(), now));
    }

    /** I-A3/I-A4/I-A5：撤销未授予 → 异常；成功递增版本并发布事件。 */
    public void revoke(RoleId roleId, Instant now) {
        if (roles.remove(roleId) == null) {
            throw new DomainException("ROLE_NOT_GRANTED", "用户未被授予该角色，无法撤销");
        }
        version = version.next();
        record(new RoleRevoked(userId, roleId, version.value(), now));
    }

    public UserId userId() { return userId; }

    /** 当前权威权限版本（值对象，不可变）。 */
    public UserPermissionVersion version() { return version; }

    /** 只读视图：不暴露可变引用。 */
    public List<RoleId> roleIds() {
        return Collections.unmodifiableList(new ArrayList<>(roles.keySet()));
    }
}
