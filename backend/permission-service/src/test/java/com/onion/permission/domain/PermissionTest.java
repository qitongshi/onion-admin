package com.onion.permission.domain;

import com.onion.common.domain.DomainException;
import com.onion.permission.domain.event.PermissionCreated;
import com.onion.permission.domain.event.PermissionDisabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Permission 聚合行为规格（同源 doc/test-strategy-iam.md：PM-01）。 */
@DisplayName("权限聚合")
class PermissionTest {

    static final Instant T0 = Instant.parse("2026-12-15T12:10:00Z");

    @Test
    @DisplayName("PM-01 合法权限编码创建并发布 PermissionCreated")
    void createValid() {
        Permission p = Permission.create(
                new PermissionCode("user:create"),
                PermissionType.API,
                "创建用户", T0);
        assertThat(p.type()).isEqualTo(PermissionType.API);
        assertThat(p.pullEvents()).singleElement().isInstanceOf(PermissionCreated.class);
    }

    @Test
    @DisplayName("PM-01 无冒号操作段 → 格式规约拒绝")
    void invalidCode() {
        assertThatThrownBy(() -> new PermissionCode("user"))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("资源:操作");
    }

    @Test
    @DisplayName("停用权限可逆")
    void disable() {
        Permission p = Permission.create(new PermissionCode("user:delete"), PermissionType.BUTTON, "删除", T0);
        p.pullEvents();
        p.disable(T0);
        assertThat(p.enabled()).isFalse();
        assertThat(p.pullEvents()).singleElement().isInstanceOf(PermissionDisabled.class);
        p.enable(T0.plusSeconds(1));
        assertThat(p.enabled()).isTrue();
    }
}
