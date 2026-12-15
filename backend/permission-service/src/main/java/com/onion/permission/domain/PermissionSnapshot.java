package com.onion.permission.domain;

import java.util.Set;

/**
 * 会话权限快照（端口，防腐层语义）：用户经 ENABLED 角色获得的权限并集。
 * 鉴权唯一真相在服务端会话态（统一语言）。
 */
public interface PermissionSnapshot {
    Set<PermissionCode> permissionCodes();
}
