package com.onion.permission.application;

import com.onion.common.domain.DomainEventPublisher;
import com.onion.permission.domain.RoleAssignment;
import com.onion.permission.domain.RoleAssignmentRepository;
import com.onion.permission.domain.RoleId;
import com.onion.permission.domain.RoleStatusProvider;
import com.onion.permission.domain.UserId;

import java.time.Instant;

/**
 * 授予角色用例（应用层）：只编排领域能力——加载聚合、读取角色状态、委托聚合授予、保存、发布事件。
 * 业务规则（去重 / 仅 ENABLED / 版本递增）全部由 RoleAssignment 聚合守护。
 */
public class GrantRoleUseCase {

    private final RoleAssignmentRepository assignments;
    private final RoleStatusProvider roles;
    private final DomainEventPublisher publisher;

    public GrantRoleUseCase(RoleAssignmentRepository assignments,
                            RoleStatusProvider roles,
                            DomainEventPublisher publisher) {
        this.assignments = assignments;
        this.roles = roles;
        this.publisher = publisher;
    }

    /**
     * @return 授予后该用户的权威权限版本（幂等授予返回当前版本）
     */
    public long execute(UserId userId, RoleId roleId, Instant now, String grantedBy) {
        RoleAssignment assignment = assignments.ofUser(userId)
                .orElseGet(() -> RoleAssignment.forUser(userId));

        boolean roleEnabled = roles.isEnabled(roleId); // 读取事实，判定仍在聚合内
        assignment.grant(roleId, now, grantedBy, roleEnabled);

        assignments.save(assignment);
        publisher.publishAll(assignment.pullEvents());
        return assignment.version().value();
    }
}
