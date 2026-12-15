package com.onion.permission.domain;

/**
 * 角色状态查询端口（领域层定义）：供应用用例在授予前确认角色是否 ENABLED。
 * 应用层只读取状态作为事实传入聚合，不在应用层重写业务判定。
 */
public interface RoleStatusProvider {

    boolean isEnabled(RoleId roleId);
}
