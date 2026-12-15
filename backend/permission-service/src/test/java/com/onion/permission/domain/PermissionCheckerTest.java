package com.onion.permission.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** PermissionChecker + DataScopeResolver 行为规格（PC-01~03、DS-01~04）。 */
@DisplayName("鉴权与数据范围")
class PermissionCheckerTest {

    static final PermissionCode USER_CREATE = new PermissionCode("user:create");

    /** 权限快照：用户在会话中持有的权限并集（来自 ENABLED 角色）。 */
    static class StubPermissionSnapshot implements PermissionSnapshot {
        private final Set<PermissionCode> codes;
        StubPermissionSnapshot(PermissionCode... codes) { this.codes = Set.of(codes); }
        @Override public Set<PermissionCode> permissionCodes() { return codes; }
    }

    @Test
    @DisplayName("PC-01 持权限的 ENABLED 角色 → 鉴权允许（并集）")
    void PC01_allow() {
        PermissionChecker checker = new PermissionChecker();
        assertThat(checker.check(new StubPermissionSnapshot(USER_CREATE), USER_CREATE)).isTrue();
    }

    @Test
    @DisplayName("PC-02 权限并集：多角色权限合并后命中")
    void PC02_union() {
        PermissionChecker checker = new PermissionChecker();
        PermissionSnapshot snap = new StubPermissionSnapshot(
                new PermissionCode("role:list"), USER_CREATE);
        assertThat(checker.check(snap, USER_CREATE)).isTrue();
    }

    @Test
    @DisplayName("PC-03 会话态未持有权限 → 拒绝（撤销后重算即生效）")
    void PC03_deny() {
        PermissionChecker checker = new PermissionChecker();
        assertThat(checker.check(new StubPermissionSnapshot(), USER_CREATE)).isFalse();
    }

    @Test
    @DisplayName("DS-01 无数据范围规则 → SELF 收窄，不得返回本组织数据")
    void DS01_defaultSelf() {
        DataScopeRule rule = DataScopeRule.self();
        DataScopeResolver resolver = new DataScopeResolver(orgId -> "/hq/dev/");
        DataScopeResult result = resolver.resolve(rule, "u-1", "/hq/dev/");

        assertThat(result.scopeType()).isEqualTo(DataScopeType.SELF);
        assertThat(result.visibleOrgPaths()).isEmpty();  // 仅本人，无组织路径可见
    }

    @Test
    @DisplayName("DS-02 ORG_AND_CHILD 按组织路径前缀展开子树")
    void DS02_orgAndChild() {
        DataScopeResolver resolver = new DataScopeResolver(orgId -> "/hq/dev/");
        DataScopeResult result = resolver.resolve(DataScopeRule.orgAndChild(), "u-1", "/hq/dev/");

        assertThat(result.scopeType()).isEqualTo(DataScopeType.ORG_AND_CHILD);
        assertThat(result.visibleOrgPaths()).containsExactly("/hq/dev/"); // 前缀匹配锚点
    }

    @Test
    @DisplayName("DS-03 CUSTOM 指定组织精确匹配，不展开子树")
    void DS03_customExact() {
        DataScopeResolver resolver = new DataScopeResolver(orgId -> "/hq/other/");
        DataScopeResult result = resolver.resolve(DataScopeRule.custom(List.of("org-1")), "u-1", "/hq/dev/");

        assertThat(result.scopeType()).isEqualTo(DataScopeType.CUSTOM);
        assertThat(result.customOrgIds()).containsExactly("org-1");
        assertThat(result.expandSubtree()).isFalse(); // 精确匹配，不展开
    }

    @Test
    @DisplayName("DS-04 组织路径来自会话快照，移动后重新解析即生效")
    void DS04_snapshotRefresh() {
        // OrgPathProvider 返回新路径 → 再次解析得到新范围（快照失效语义）
        String[] currentPath = {"/old/dept/"};
        DataScopeResolver resolver = new DataScopeResolver(orgId -> currentPath[0]);
        DataScopeResult before = resolver.resolve(DataScopeRule.org(), "u-1", currentPath[0]);
        currentPath[0] = "/new/dept/"; // 模拟组织移动后快照刷新
        DataScopeResult after = resolver.resolve(DataScopeRule.org(), "u-1", currentPath[0]);

        assertThat(before.visibleOrgPaths()).containsExactly("/old/dept/");
        assertThat(after.visibleOrgPaths()).containsExactly("/new/dept/");
    }
}
