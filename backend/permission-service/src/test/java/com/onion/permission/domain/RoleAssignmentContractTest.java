package com.onion.permission.domain;

import com.onion.permission.domain.event.RoleGranted;
import com.onion.permission.domain.event.RoleRevoked;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CC-03 生产端契约：RoleAssignment 每次「有效」变更恰好产生一条携带原始 UserId 的事件，
 * 供下游 ACL 映射并推进权威权限版本；幂等变更不产生事件，避免误触发版本递增。
 */
@DisplayName("CC-03 授权变更事件契约（生产端）")
class RoleAssignmentContractTest {

    static final Instant T0 = Instant.parse("2026-12-15T12:30:00Z");

    @Test
    @DisplayName("授予 → 恰好一条 RoleGranted，载荷原始 UserId 可被 ACL 读取")
    void grantEmitsExactlyOneEvent() {
        UserId uid = new UserId("a-raw-user-id");
        RoleAssignment assignment = RoleAssignment.forUser(uid);
        assignment.grant(new RoleId("role-1"), T0, "admin");

        List<?> events = assignment.pullEvents();
        assertThat(events).singleElement().isInstanceOf(RoleGranted.class);
        RoleGranted event = (RoleGranted) events.get(0);
        assertThat(event.userId().value()).isEqualTo("a-raw-user-id"); // 原始标识供 ACL 映射
        assertThat(event.newVersion()).isEqualTo(2L);                  // 权威版本供下游重算
        assertThat(event.occurredAt()).isEqualTo(T0);
    }

    @Test
    @DisplayName("撤销 → 恰好一条 RoleRevoked；幂等授予不产生事件（不误触发版本递增）")
    void revokeAndIdempotentGrantDoNotOverEmit() {
        UserId uid = new UserId("a-raw-user-id");
        RoleAssignment assignment = RoleAssignment.forUser(uid);
        RoleId role = new RoleId("role-1");
        assignment.grant(role, T0, "admin");
        assignment.pullEvents();

        assignment.grant(role, T0.plusSeconds(1), "admin"); // 幂等
        assertThat(assignment.pullEvents()).isEmpty();

        assignment.revoke(role, T0.plusSeconds(2));
        List<?> events = assignment.pullEvents();
        assertThat(events).singleElement().isInstanceOf(RoleRevoked.class);
        assertThat(((RoleRevoked) events.get(0)).newVersion()).isEqualTo(3L);
    }
}
