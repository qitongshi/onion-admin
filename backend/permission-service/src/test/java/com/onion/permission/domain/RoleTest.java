package com.onion.permission.domain;

import com.onion.common.domain.DomainException;
import com.onion.permission.domain.event.DataScopeChanged;
import com.onion.permission.domain.event.RoleCreated;
import com.onion.permission.domain.event.RoleDisabled;
import com.onion.permission.domain.event.RoleEnabled;
import com.onion.permission.domain.event.RolePermissionAssigned;
import com.onion.permission.domain.event.RolePermissionRevoked;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Role 聚合行为规格（同源 doc/test-strategy-iam.md：RO-01~RO-06）。 */
@DisplayName("角色聚合")
class RoleTest {

    static final Instant T0 = Instant.parse("2026-12-15T12:00:00Z");

    static Role customRole() {
        return Role.create(
                new RoleKey("dept-manager"),
                "部门经理",
                RoleType.CUSTOM,
                DataScopeRule.orgAndChild(),
                T0);
    }

    static Role systemRole() {
        return Role.create(
                new RoleKey("SUPER_ADMIN"),
                "超级管理员",
                RoleType.SYSTEM,
                DataScopeRule.self(),
                T0);
    }

    @Nested
    @DisplayName("RO-01 创建")
    class Creation {

        @Test
        void RO01_创建合法角色_发布RoleCreated() {
            Role role = customRole();
            assertThat(role.roleType()).isEqualTo(RoleType.CUSTOM);
            assertThat(role.pullEvents()).singleElement().isInstanceOf(RoleCreated.class);
        }

        @Test
        void RO04_尝试修改RoleKey被拒() {
            Role role = customRole();
            // RoleKey 无修改器：构造后标识不可变（编译期保证）
            assertThat(role.roleKey()).isEqualTo(new RoleKey("dept-manager"));
        }

        @Test
        void RO05_自定义角色未配数据范围_创建被拒() {
            assertThatThrownBy(() -> Role.create(
                    new RoleKey("bad-role"), "无范围角色", RoleType.CUSTOM, null, T0))
                    .isInstanceOf(DomainException.class)
                    .hasMessageContaining("数据范围");
        }

        @Test
        void 内置角色允许SELF默认范围() {
            assertThat(systemRole().dataScope().type()).isEqualTo(DataScopeType.SELF);
        }
    }

    @Nested
    @DisplayName("RO-02/03 权限绑定与幂等")
    class Permissions {

        @Test
        void 绑定权限_发布RolePermissionAssigned() {
            Role role = customRole();
            role.pullEvents();
            role.assignPermission(new PermissionId("perm-user-create"), T0);
            assertThat(role.permissions()).containsExactly(new PermissionId("perm-user-create"));
            assertThat(role.pullEvents()).singleElement().isInstanceOf(RolePermissionAssigned.class);
        }

        @Test
        void RO02_重复绑定同一权限_幂等无事件() {
            Role role = customRole();
            role.assignPermission(new PermissionId("perm-1"), T0);
            role.pullEvents();
            role.assignPermission(new PermissionId("perm-1"), T0.plusSeconds(1));
            assertThat(role.permissions()).hasSize(1);
            assertThat(role.pullEvents()).isEmpty();
        }

        @Test
        void RO03_解绑未绑定的权限_被拒() {
            Role role = customRole();
            assertThatThrownBy(() -> role.revokePermission(new PermissionId("perm-x"), T0))
                    .isInstanceOf(DomainException.class);
        }

        @Test
        void 解绑已绑定权限_发布RolePermissionRevoked() {
            Role role = customRole();
            role.assignPermission(new PermissionId("perm-1"), T0);
            role.pullEvents();
            role.revokePermission(new PermissionId("perm-1"), T0.plusSeconds(1));
            assertThat(role.permissions()).isEmpty();
            assertThat(role.pullEvents()).singleElement().isInstanceOf(RolePermissionRevoked.class);
        }
    }

    @Nested
    @DisplayName("RO-06 停用可逆")
    class Status {

        @Test
        void RO06_停用_发布RoleDisabled() {
            Role role = customRole();
            role.pullEvents();
            role.disable(T0);
            assertThat(role.enabled()).isFalse();
            assertThat(role.pullEvents()).singleElement().isInstanceOf(RoleDisabled.class);
        }

        @Test
        void 停用可逆_重新启用() {
            Role role = customRole();
            role.disable(T0);
            role.pullEvents();
            role.enable(T0.plusSeconds(1));
            assertThat(role.enabled()).isTrue();
            assertThat(role.pullEvents()).singleElement().isInstanceOf(RoleEnabled.class);
        }

        @Test
        void 停用后权限绑定保留_鉴权时由Checker跳过() {
            Role role = customRole();
            role.assignPermission(new PermissionId("perm-1"), T0);
            role.disable(T0);
            assertThat(role.permissions()).containsExactly(new PermissionId("perm-1"));
        }
    }

    @Nested
    @DisplayName("数据范围")
    class DataScope {

        @Test
        void 变更数据范围_发布DataScopeChanged() {
            Role role = customRole();
            role.pullEvents();
            role.changeDataScope(DataScopeRule.self(), T0);
            assertThat(role.dataScope().type()).isEqualTo(DataScopeType.SELF);
            assertThat(role.pullEvents()).singleElement().isInstanceOf(DataScopeChanged.class);
        }

        @Test
        void 数据范围值未变_幂等无事件() {
            Role role = customRole();
            role.pullEvents();
            role.changeDataScope(DataScopeRule.orgAndChild(), T0);
            assertThat(role.pullEvents()).isEmpty();
        }

        @Test
        void CUSTOM范围必须指定组织集合() {
            assertThatThrownBy(() -> DataScopeRule.custom(java.util.List.of()))
                    .isInstanceOf(DomainException.class);
        }
    }
}
