package com.onion.permission.domain;

import com.onion.common.domain.AggregateRoot;
import com.onion.permission.domain.event.PermissionCreated;
import com.onion.permission.domain.event.PermissionDisabled;

import java.time.Instant;

/**
 * 权限聚合根（权限与 RBAC 上下文）：最小授权单元 资源:操作。
 */
public class Permission extends AggregateRoot {

    private final PermissionCode code;
    private final PermissionType type;
    private final String name;
    private boolean enabled = true;

    private Permission(PermissionCode code, PermissionType type, String name) {
        this.code = code;
        this.type = type;
        this.name = name;
    }

    public static Permission create(PermissionCode code, PermissionType type, String name, Instant now) {
        Permission p = new Permission(code, type, name);
        p.record(new PermissionCreated(code, now));
        return p;
    }

    public void disable(Instant now) {
        if (!enabled) {
            return;
        }
        enabled = false;
        record(new PermissionDisabled(code, now));
    }

    public void enable(Instant now) {
        if (enabled) {
            return;
        }
        enabled = true;
    }

    public PermissionCode code() { return code; }
    public PermissionType type() { return type; }
    public String name() { return name; }
    public boolean enabled() { return enabled; }
}
