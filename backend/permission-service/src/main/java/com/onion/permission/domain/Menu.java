package com.onion.permission.domain;

import com.onion.common.domain.AggregateRoot;
import com.onion.permission.domain.event.MenuTreeChanged;

import java.time.Instant;
import java.util.Set;

/**
 * 菜单聚合根（权限与 RBAC 上下文）：界面导航节点。
 *
 * 不变量（同源 doc/domain-model-iam.md）：
 * I-M1 单父无环；允许多个顶级节点；结构调整不改鉴权口径
 * I-M2 可见菜单由权限并集派生（无角色-菜单存储）；无权限标识且可见的菜单对全员可见
 */
public class Menu extends AggregateRoot {

    private final MenuId id;
    private final String name;
    private MenuId parentId;   // 空 = 顶级
    private final RoutePath routePath;
    private final ComponentPath componentPath;
    private final PermissionCode requiredPermission;  // 空 = 全员可见
    private final boolean visible;

    private Menu(MenuId id, String name, MenuId parentId, RoutePath routePath,
                 ComponentPath componentPath, PermissionCode requiredPermission, boolean visible) {
        this.id = id;
        this.name = name;
        this.parentId = parentId;
        this.routePath = routePath;
        this.componentPath = componentPath;
        this.requiredPermission = requiredPermission;
        this.visible = visible;
    }

    public static Menu create(MenuId id, String name, MenuId parentId, RoutePath routePath,
                              ComponentPath componentPath, PermissionCode requiredPermission,
                              boolean visible, Instant now) {
        Menu m = new Menu(id, name, parentId, routePath, componentPath, requiredPermission, visible);
        m.record(new MenuTreeChanged(id, now));
        return m;
    }

    /** I-M1：领域服务调用，改变父节点。 */
    void changeParent(MenuId newParentId, Instant now) {
        this.parentId = newParentId;
        record(new MenuTreeChanged(id, now));
    }

    /** I-M2：可见性派生——无权限标识的可见菜单对全员开放。 */
    public boolean isVisibleTo(Set<PermissionCode> userPermissions) {
        if (!visible) {
            return false;
        }
        return requiredPermission == null || userPermissions.contains(requiredPermission);
    }

    public MenuId id() { return id; }
    public String name() { return name; }
    public MenuId parentId() { return parentId; }
    public RoutePath routePath() { return routePath; }
    public ComponentPath componentPath() { return componentPath; }
    public PermissionCode requiredPermission() { return requiredPermission; }
    public boolean visible() { return visible; }
}
