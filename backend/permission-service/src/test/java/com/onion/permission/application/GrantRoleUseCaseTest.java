package com.onion.permission.application;

import com.onion.common.domain.DomainEvent;
import com.onion.common.domain.DomainEventPublisher;
import com.onion.permission.domain.RoleAssignment;
import com.onion.permission.domain.RoleAssignmentRepository;
import com.onion.permission.domain.RoleId;
import com.onion.permission.domain.RoleStatusProvider;
import com.onion.permission.domain.UserId;
import com.onion.permission.domain.event.RoleGranted;
import com.onion.permission.domain.event.RoleRevoked;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 授权应用用例行为规格：应用层只编排领域能力（加载→校验状态→授予/撤销→保存→发布事件），
 * 业务规则仍由 RoleAssignment 聚合守护；真实 UserPermissionVersion 取代测试替身 VersionCounter。
 */
@DisplayName("授权应用用例编排")
class GrantRoleUseCaseTest {

    static final Instant T0 = Instant.parse("2026-12-15T14:00:00Z");
    static final UserId UID = new UserId("user-1");
    static final RoleId R1 = new RoleId("role-1");
    static final RoleId R2 = new RoleId("role-2");

    @Test
    @DisplayName("APP-01 首次授予：创建聚合、版本1→2、发布携带新版本的 RoleGranted")
    void firstGrant() {
        InMemoryAssignments repo = new InMemoryAssignments();
        StubRoles roles = new StubRoles();
        roles.enabled.add(R1);
        RecordingPublisher publisher = new RecordingPublisher();
        GrantRoleUseCase useCase = new GrantRoleUseCase(repo, roles, publisher);

        long newVersion = useCase.execute(UID, R1, T0, "admin");

        assertThat(newVersion).isEqualTo(2L);
        assertThat(repo.store.get(UID).roleIds()).containsExactly(R1);
        assertThat(publisher.events).singleElement().isInstanceOf(RoleGranted.class);
        assertThat(((RoleGranted) publisher.events.get(0)).newVersion()).isEqualTo(2L);
    }

    @Test
    @DisplayName("APP-02 已存在用户追加授予：加载现有聚合、版本递增、事件携带新版本")
    void appendGrant() {
        InMemoryAssignments repo = new InMemoryAssignments();
        StubRoles roles = new StubRoles();
        roles.enabled.add(R1);
        roles.enabled.add(R2);
        RecordingPublisher publisher = new RecordingPublisher();
        GrantRoleUseCase useCase = new GrantRoleUseCase(repo, roles, publisher);

        useCase.execute(UID, R1, T0, "admin");
        publisher.events.clear();
        long newVersion = useCase.execute(UID, R2, T0.plusSeconds(1), "admin");

        assertThat(newVersion).isEqualTo(3L);
        assertThat(repo.store.get(UID).roleIds()).containsExactly(R1, R2);
        assertThat(((RoleGranted) publisher.events.get(0)).newVersion()).isEqualTo(3L);
    }

    @Test
    @DisplayName("APP-03 授予 DISABLED 角色：领域异常，不保存、不发布事件")
    void grantDisabledRoleRejected() {
        InMemoryAssignments repo = new InMemoryAssignments();
        StubRoles roles = new StubRoles(); // R1 未在 enabled 集合 → DISABLED
        RecordingPublisher publisher = new RecordingPublisher();
        GrantRoleUseCase useCase = new GrantRoleUseCase(repo, roles, publisher);

        assertThatThrownBy(() -> useCase.execute(UID, R1, T0, "admin"))
                .hasMessageContaining("ENABLED");
        assertThat(repo.store).isEmpty();
        assertThat(publisher.events).isEmpty();
    }

    @Test
    @DisplayName("APP-04 幂等授予：版本不递增、不发布事件")
    void idempotentGrant() {
        InMemoryAssignments repo = new InMemoryAssignments();
        StubRoles roles = new StubRoles();
        roles.enabled.add(R1);
        RecordingPublisher publisher = new RecordingPublisher();
        GrantRoleUseCase useCase = new GrantRoleUseCase(repo, roles, publisher);

        useCase.execute(UID, R1, T0, "admin");
        publisher.events.clear();
        long newVersion = useCase.execute(UID, R1, T0.plusSeconds(1), "admin");

        assertThat(newVersion).isEqualTo(2L);
        assertThat(publisher.events).isEmpty();
    }

    @Test
    @DisplayName("APP-05 撤销角色：版本递增、发布 RoleRevoked 事件")
    void revoke() {
        InMemoryAssignments repo = new InMemoryAssignments();
        StubRoles roles = new StubRoles();
        roles.enabled.add(R1);
        RecordingPublisher publisher = new RecordingPublisher();
        new GrantRoleUseCase(repo, roles, publisher).execute(UID, R1, T0, "admin");
        publisher.events.clear();

        RevokeRoleUseCase revoke = new RevokeRoleUseCase(repo, publisher);
        long newVersion = revoke.execute(UID, R1, T0.plusSeconds(2));

        assertThat(newVersion).isEqualTo(3L);
        assertThat(repo.store.get(UID).roleIds()).isEmpty();
        assertThat(publisher.events).singleElement().isInstanceOf(RoleRevoked.class);
        assertThat(((RoleRevoked) publisher.events.get(0)).newVersion()).isEqualTo(3L);
    }

    // ---- 端口测试替身 ----

    static class InMemoryAssignments implements RoleAssignmentRepository {
        final Map<UserId, RoleAssignment> store = new HashMap<>();
        public Optional<RoleAssignment> ofUser(UserId userId) { return Optional.ofNullable(store.get(userId)); }
        public void save(RoleAssignment assignment) { store.put(assignment.userId(), assignment); }
    }

    static class StubRoles implements RoleStatusProvider {
        final Set<RoleId> enabled = new HashSet<>();
        public boolean isEnabled(RoleId roleId) { return enabled.contains(roleId); }
    }

    static class RecordingPublisher implements DomainEventPublisher {
        final List<DomainEvent> events = new ArrayList<>();
        public void publishAll(List<DomainEvent> events) { this.events.addAll(events); }
    }
}
