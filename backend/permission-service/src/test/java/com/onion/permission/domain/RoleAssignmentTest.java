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

/** RoleAssignment 聚合行为规格（同源 doc/test-strategy-iam.md：AS-01~AS-05 + I-A5）。 */
@DisplayName("授权聚合")
class RoleAssignmentTest {

    static final Instant T0 = Instant.parse("2026-12-15T12:30:00Z");
    static final UserId UID = new UserId("user-1");
    static final RoleId R1 = new RoleId("role-1");
    static final RoleId R2 = new RoleId("role-2");

    @Test
    @DisplayName("AS-01 授予角色：去重列表含角色，发布携带新版本的 RoleGranted")
    void grant() {
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assignment.grant(R1, T0, "admin");

        assertThat(assignment.roleIds()).containsExactly(R1);
        List<?> events = assignment.pullEvents();
        assertThat(events).singleElement().isInstanceOf(RoleGranted.class);
        RoleGranted granted = (RoleGranted) events.get(0);
        assertThat(granted.userId()).isEqualTo(UID);
        assertThat(granted.roleId()).isEqualTo(R1);
        assertThat(granted.newVersion()).isEqualTo(2L); // 初始 1 → 首次授予 2
    }

    @Test
    @DisplayName("AS-02 重复授予同一角色：幂等无事件、版本不变")
    void duplicateGrant() {
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assignment.grant(R1, T0, "admin");
        assignment.pullEvents();
        assignment.grant(R1, T0.plusSeconds(1), "admin");

        assertThat(assignment.roleIds()).hasSize(1);
        assertThat(assignment.pullEvents()).isEmpty();
        assertThat(assignment.version().value()).isEqualTo(2L);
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
    @DisplayName("AS-05 撤销：发布携带新版本的 RoleRevoked")
    void revoke() {
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assignment.grant(R1, T0, "admin");
        assignment.pullEvents();
        assignment.revoke(R1, T0.plusSeconds(1));

        assertThat(assignment.roleIds()).isEmpty();
        List<?> events = assignment.pullEvents();
        assertThat(events).singleElement().isInstanceOf(RoleRevoked.class);
        assertThat(((RoleRevoked) events.get(0)).newVersion()).isEqualTo(3L); // 授予 2 → 撤销 3
    }

    @Test
    @DisplayName("I-A5 版本严格单调递增：初始1→授予2→授予3→撤销4；幂等授予不递增")
    void versionBump() {
        RoleAssignment assignment = RoleAssignment.forUser(UID);
        assertThat(assignment.version().value()).isEqualTo(1L);

        assignment.grant(R1, T0, "admin");
        assertThat(assignment.version().value()).isEqualTo(2L);

        assignment.grant(R2, T0.plusSeconds(1), "admin");
        assertThat(assignment.version().value()).isEqualTo(3L);

        assignment.revoke(R1, T0.plusSeconds(2));
        assertThat(assignment.version().value()).isEqualTo(4L);

        assignment.grant(R2, T0.plusSeconds(3), "admin"); // R2 仍在集合中：幂等，版本仍 4
        assertThat(assignment.version().value()).isEqualTo(4L);
    }
}
