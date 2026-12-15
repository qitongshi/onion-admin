package com.onion.permission.application;

import com.onion.common.domain.DomainException;
import com.onion.common.domain.DomainEventPublisher;
import com.onion.permission.domain.RoleAssignment;
import com.onion.permission.domain.RoleAssignmentRepository;
import com.onion.permission.domain.RoleId;
import com.onion.permission.domain.UserId;

import java.time.Instant;

/**
 * 撤销角色用例（应用层）：编排加载→委托聚合撤销→保存→发布事件；规则由聚合守护。
 */
public class RevokeRoleUseCase {

    private final RoleAssignmentRepository assignments;
    private final DomainEventPublisher publisher;

    public RevokeRoleUseCase(RoleAssignmentRepository assignments, DomainEventPublisher publisher) {
        this.assignments = assignments;
        this.publisher = publisher;
    }

    /**
     * @return 撤销后该用户的权威权限版本
     */
    public long execute(UserId userId, RoleId roleId, Instant now) {
        RoleAssignment assignment = assignments.ofUser(userId)
                .orElseThrow(() -> new DomainException("ASSIGNMENT_NOT_FOUND", "该用户无授权记录，无法撤销"));

        assignment.revoke(roleId, now);

        assignments.save(assignment);
        publisher.publishAll(assignment.pullEvents());
        return assignment.version().value();
    }
}
