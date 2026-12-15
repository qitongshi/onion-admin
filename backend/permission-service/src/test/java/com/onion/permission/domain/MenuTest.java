package com.onion.permission.domain;

import com.onion.common.domain.DomainException;
import com.onion.permission.domain.event.MenuTreeChanged;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Menu 聚合行为规格（同源 doc/test-strategy-iam.md：PM-02~PM-04）。 */
@DisplayName("菜单聚合")
class MenuTest {

    static final Instant T0 = Instant.parse("2026-12-15T12:50:00Z");

    @Test
    @DisplayName("创建菜单：多顶级合法（parentId 为空）")
    void PM03_multipleTopLevel() {
        Menu m1 = Menu.create(new MenuId("m1"), "系统管理", null,
                new RoutePath("/system"), new ComponentPath("SystemLayout"), null, true, T0);
        Menu m2 = Menu.create(new MenuId("m2"), "用户管理", null,
                new RoutePath("/user"), new ComponentPath("UserList"),
                new PermissionCode("user:list"), true, T0);

        assertThat(m1.parentId()).isNull();
        assertThat(m2.parentId()).isNull();
        assertThat(m1.pullEvents()).singleElement().isInstanceOf(MenuTreeChanged.class);
    }

    @Test
    @DisplayName("PM02 防环：不能把菜单移到自己的后代之下")
    void PM02_cycle() {
        InMemoryMenuRepository repo = new InMemoryMenuRepository();
        Menu a = Menu.create(new MenuId("a"), "A", null, new RoutePath("/a"),
                new ComponentPath("A"), null, true, T0);
        Menu b = Menu.create(new MenuId("b"), "B", a.id(), new RoutePath("/b"),
                new ComponentPath("B"), null, true, T0);
        repo.save(a); repo.save(b);
        MenuTreeService service = new MenuTreeService(repo);

        assertThatThrownBy(() -> service.move(a.id(), b.id(), T0))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("环");
    }

    @Test
    @DisplayName("合法移动：结构调整发布 MenuTreeChanged，不改变鉴权口径")
    void move() {
        InMemoryMenuRepository repo = new InMemoryMenuRepository();
        Menu a = Menu.create(new MenuId("a"), "A", null, new RoutePath("/a"),
                new ComponentPath("A"), null, true, T0);
        Menu b = Menu.create(new MenuId("b"), "B", null, new RoutePath("/b"),
                new ComponentPath("B"), null, true, T0);
        repo.save(a); repo.save(b);
        MenuTreeService service = new MenuTreeService(repo);

        service.move(b.id(), a.id(), T0);
        assertThat(repo.findById(b.id()).get().parentId()).isEqualTo(a.id());
    }

    @Test
    @DisplayName("PM04 无权限标识且可见的菜单对全员可见")
    void PM04_publicMenu() {
        Menu publicMenu = Menu.create(new MenuId("m1"), "首页", null, new RoutePath("/home"),
                new ComponentPath("Home"), null, true, T0);
        Menu guarded = Menu.create(new MenuId("m2"), "报表", null, new RoutePath("/report"),
                new ComponentPath("Report"), new PermissionCode("report:view"), true, T0);

        assertThat(publicMenu.isVisibleTo(java.util.Set.of())).isTrue();   // 全员可见
        assertThat(guarded.isVisibleTo(java.util.Set.of())).isFalse();      // 无权限不可见
        assertThat(guarded.isVisibleTo(java.util.Set.of(new PermissionCode("report:view")))).isTrue();
    }
}
