package com.onion.permission.domain;

import java.util.Optional;

/** 授权聚合仓储端口（领域层定义，基础设施层实现）。 */
public interface RoleAssignmentRepository {

    /** 按用户自然键加载其授权聚合。 */
    Optional<RoleAssignment> ofUser(UserId userId);

    /** 持久化授权聚合（含其权威权限版本）。 */
    void save(RoleAssignment assignment);
}
