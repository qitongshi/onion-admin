package com.onion.permission.domain;

import com.onion.common.domain.AggregateRoot;
import com.onion.common.domain.DomainException;
import com.onion.permission.domain.event.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 角色聚合根（权限与 RBAC 上下文）。
 *
 * 不变量（同源 doc/domain-model-iam.md）：
 * I-R1 RoleKey 全局唯一、创建后不可变
 * I-R2 SYSTEM 角色禁删、禁改标识（SUPER_ADMIN 内置不可删）
 * I-R3 权限集合在聚合内维护（无独立关联表 CRUD），绑定去重
 * I-R4 CUSTOM 角色必须配置数据范围；无规则按 SELF 收窄，不得返回本组织数据
 * I-R5 幂等：值未变 → 不改状态、不发事件、不递增权限版本
 */
public class Role extends AggregateRoot {

    private final RoleKey roleKey;
    private final String name;
    private final RoleType roleType;
    private final Set<PermissionId> permissions = new LinkedHashSet<>();
    private DataScopeRule dataScope;
    private boolean enabled = true;

    private Role(RoleKey roleKey, String name, RoleType roleType, DataScopeRule dataScope) {
        this.roleKey = roleKey;
        this.name = name;
        this.roleType = roleType;
        this.dataScope = dataScope;
    }

    /**
     * 创建角色：CUSTOM 必须显式配置数据范围规则（I-R4）；SYSTEM 默认 SELF。
     */
    public static Role create(RoleKey key, String name, RoleType type, DataScopeRule dataScope, Instant occurredAt) {
        if (type == RoleType.CUSTOM && dataScope == null) {
            throw new DomainException("DATA_SCOPE_REQUIRED", "自定义角色必须配置数据范围规则");
        }
        Role role = new Role(key, name, type, dataScope == null ? DataScopeRule.self() : dataScope);
        role.record(new RoleCreated(key, occurredAt));
        return role;
    }

    /** I-R3/I-R5：聚合内维护权限集合，绑定去重；值未变幂等无事件。 */
    public void assignPermission(PermissionId permissionId, Instant now) {
        if (permissions.contains(permissionId)) {
            return;
        }
        permissions.add(permissionId);
        record(new RolePermissionAssigned(roleKey, permissionId, now));
    }

    /** I-R3：解绑未绑定的权限 → 领域异常。 */
    public void revokePermission(PermissionId permissionId, Instant now) {
        if (!permissions.remove(permissionId)) {
            throw new DomainException("PERMISSION_NOT_BOUND", "角色未绑定该权限，无法解绑");
        }
        record(new RolePermissionRevoked(roleKey, permissionId, now));
    }

    /** I-R5：数据范围值未变幂等。 */
    public void changeDataScope(DataScopeRule newScope, Instant now) {
        if (newScope == null) {
            throw new DomainException("DATA_SCOPE_REQUIRED", "数据范围不能为空");
        }
        if (dataScope.equals(newScope)) {
            return;
        }
        this.dataScope = newScope;
        record(new DataScopeChanged(roleKey, now));
    }

    public void disable(Instant now) {
        if (!enabled) {
            return;
        }
        enabled = false;
        record(new RoleDisabled(roleKey, now));
    }

    public void enable(Instant now) {
        if (enabled) {
            return;
        }
        enabled = true;
        record(new RoleEnabled(roleKey, now));
    }

    /** I-R2：SYSTEM 角色禁删（SUPER_ADMIN 等内置角色）。 */
    public void assertDeletable() {
        if (roleType == RoleType.SYSTEM) {
            throw new DomainException("SYSTEM_ROLE_IMMUTABLE", "系统内置角色禁止删除");
        }
    }

    public RoleKey roleKey() { return roleKey; }
    public String name() { return name; }
    public RoleType roleType() { return roleType; }
    public DataScopeRule dataScope() { return dataScope; }
    public boolean enabled() { return enabled; }

    /** 只读视图：权限集合在聚合内维护，不暴露可变引用。 */
    public List<PermissionId> permissions() {
        return Collections.unmodifiableList(new ArrayList<>(permissions));
    }
}
