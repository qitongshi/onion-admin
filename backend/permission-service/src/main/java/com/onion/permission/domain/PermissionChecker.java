package com.onion.permission.domain;

import java.util.Set;

/**
 * 鉴权领域服务：权限并集判定。
 * 从会话态权限快照取并集；不自己加载聚合、不做数据范围（那是 DataScopeResolver 的事）。
 */
public class PermissionChecker {

    /** 用户是否持有指定权限（并集命中即允许）。 */
    public boolean check(PermissionSnapshot snapshot, PermissionCode required) {
        if (snapshot == null || required == null) {
            return false;
        }
        Set<PermissionCode> held = snapshot.permissionCodes();
        return held != null && held.contains(required);
    }

    /** 派生可见菜单：权限并集 + 菜单自身可见性规则（I-M2）。 */
    public boolean canSeeMenu(PermissionSnapshot snapshot, Menu menu) {
        return menu.isVisibleTo(snapshot == null ? Set.of() : snapshot.permissionCodes());
    }
}
