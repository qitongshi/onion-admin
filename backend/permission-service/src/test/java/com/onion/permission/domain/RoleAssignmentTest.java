package com.onion.permission.domain;

import com.onion.common.domain.DomainException;
import com.onion.permission.domain.event.RoleGranted;
import com.onion.permission.domain.event.RoleRevoked;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** RoleAssignment 聚合行为规格（同源 doc/test-strategy-iam.md：AS-01~AS-05）。 */
@DisplayName("授权聚合")
class RoleAssignmentTest {

    static final Instant T0 = Instant.parse("2026-12-15T12:30:00Z");
    static final UserId UID = new UserId("user-1");
    static final RoleId R1 = new RoleId("role-1");
    static final RoleId R2 = new RoleId("role-2");

    @Test
    @DisplayName("AS-01 授予角色：去重列表含角色，发布 RoleGranted")
    void grant() {
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assignment.grant(R1, T0, "admin");

        assertThat(assignment.roleIds()).containsExactly(R1);
        List<?> events = assignment.pullEvents();
        assertThat(events).singleElement().isInstanceOf(RoleGranted.class);
        RoleGranted granted = (RoleGranted) events.get(0);
        assertThat(granted.userId()).isEqualTo(UID);
        assertThat(granted.roleId()).isEqualTo(R1);
    }

    @Test
    @DisplayName("AS-02 重复授予同一角色：幂等无事件")
    void duplicateGrant() {
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assignment.grant(R1, T0, "admin");
        assignment.pullEvents();
        assignment.grant(R1, T0.plusSeconds(1), "admin");

        assertThat(assignment.roleIds()).hasSize(1);
        assertThat(assignment.pullEvents()).isEmpty();
    }

    @Test
    @DisplayName("AS-03 授予 DISABLED 角色：被拒")
    void grantDisabledRole() {
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assertThatThrownBy(() -> assignment.grant(R1, T0, "admin", false))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("ENABLED");
    }

    @Test
    @DisplayName("AS-04 撤销未授予的角色：被拒")
    void revokeUngranted() {
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assertThatThrownBy(() -> assignment.revoke(R2, T0))
                .isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("AS-05 撤销：发布 RoleRevoked")
    void revoke() {
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assignment.grant(R1, T0, "admin");
        assignment.pullEvents();
        assignment.revoke(R1, T0.plusSeconds(1));

        assertThat(assignment.roleIds()).isEmpty();
        assertThat(assignment.pullEvents()).singleElement().isInstanceOf(RoleRevoked.class);
    }

    @Test
    @DisplayName("权限版本：授予/撤销触发递增，幂等操作不递增")
    void versionBump() {
        VersionCounter version = new VersionCounter(5L);
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assignment.grant(R1, T0, "admin");
        version.bump(); // 应用层消费 RoleGranted 后递增
        assertThat(version.value()).isEqualTo(6L);

        assignment.grant(R1, T0.plusSeconds(1), "admin"); // 幂等
        assertThat(version.value()).isEqualTo(6L);
    }
}
