package com.onion.permission.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 用户权限版本值对象行为规格（同源 doc/domain-model-iam.md：I-A5）。 */
@DisplayName("用户权限版本值对象")
class UserPermissionVersionTest {

    @Test
    @DisplayName("PV-01 初始版本为 1")
    void initial() {
        assertThat(UserPermissionVersion.initial().value()).isEqualTo(1L);
    }

    @Test
    @DisplayName("PV-02 next 严格 +1，返回新实例（不可变），原对象不变")
    void nextIsImmutableAndIncrements() {
        UserPermissionVersion v1 = UserPermissionVersion.initial();
        UserPermissionVersion v2 = v1.next();

        assertThat(v2.value()).isEqualTo(v1.value() + 1);
        assertThat(v2).isNotSameAs(v1);
        assertThat(v1.value()).isEqualTo(1L);
    }

    @Test
    @DisplayName("PV-03 非法版本（<1）被拒")
    void rejectsIllegalValue() {
        assertThatThrownBy(() -> new UserPermissionVersion(0L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("PV-04 值相等即对象相等（值对象语义）")
    void valueEquality() {
        assertThat(new UserPermissionVersion(7L)).isEqualTo(new UserPermissionVersion(7L));
        assertThat(new UserPermissionVersion(7L)).isNotEqualTo(new UserPermissionVersion(8L));
    }
}
