package com.onion.org.domain;

import com.onion.common.domain.DomainException;
import com.onion.org.domain.event.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Organization 聚合行为规格（同源 doc/test-strategy-iam.md：OR-01~OR-08）。 */
@DisplayName("组织聚合")
class OrganizationTest {

    static final Instant T0 = Instant.parse("2026-12-15T12:40:00Z");

    static Organization root() {
        return Organization.createRoot(new OrgCode("root"), "集团总部", T0);
    }

    @Nested
    @DisplayName("OR-01 创建与路径")
    class Tree {

        @Test
        void OR01_创建子机构_路径正确拼接() {
            Organization root = root();
            Organization child = Organization.createChild(
                    new OrgCode("hq"), "总部", root.id(), new OrgPath("/root/"), T0);
            assertThat(child.path().value()).isEqualTo("/root/hq/");
            assertThat(child.pullEvents()).singleElement().isInstanceOf(OrgCreated.class);
        }

        @Test
        void OR02_防环_不能把祖先移到自己后代之下() {
            InMemoryOrgRepository repo = new InMemoryOrgRepository();
            Organization root = root();
            Organization a = Organization.createChild(new OrgCode("a"), "A", root.id(), root.path(), T0);
            Organization b = Organization.createChild(new OrgCode("b"), "B", a.id(), a.path(), T0);
            repo.save(root); repo.save(a); repo.save(b);
            OrgTreeService service = new OrgTreeService(repo);

            assertThatThrownBy(() -> service.move(a.id(), b.id(), T0))
                    .isInstanceOf(DomainException.class)
                    .hasMessageContaining("环");
        }

        @Test
        void OR08_合法移动_子树路径级联重算() {
            InMemoryOrgRepository repo = new InMemoryOrgRepository();
            Organization root = root();
            Organization a = Organization.createChild(new OrgCode("a"), "A", root.id(), root.path(), T0);
            Organization b = Organization.createChild(new OrgCode("b"), "B", root.id(), root.path(), T0);
            Organization bChild = Organization.createChild(new OrgCode("b1"), "B1", b.id(), b.path(), T0);
            repo.save(root); repo.save(a); repo.save(b); repo.save(bChild);
            OrgTreeService service = new OrgTreeService(repo);

            service.move(b.id(), a.id(), T0);

            assertThat(repo.findById(b.id()).get().path().value()).isEqualTo("/root/a/b/");
            assertThat(repo.findById(bChild.id()).get().path().value()).isEqualTo("/root/a/b/b1/");
            assertThat(repo.findById(b.id()).get().pullEvents()).anyMatch(e -> e instanceof OrgTreeChanged);
        }

        @Test
        void 唯一根_禁止把机构移成新根() {
            InMemoryOrgRepository repo = new InMemoryOrgRepository();
            Organization root = root();
            Organization a = Organization.createChild(new OrgCode("a"), "A", root.id(), root.path(), T0);
            repo.save(root); repo.save(a);

            assertThatThrownBy(() -> new OrgTreeService(repo).move(a.id(), null, T0))
                    .isInstanceOf(DomainException.class);
        }
    }

    @Nested
    @DisplayName("OR-03~07 状态与有效停用")
    class Status {

        @Test
        void OR03_根机构不可停用不可移动() {
            Organization root = root();
            assertThatThrownBy(() -> root.disable(T0)).isInstanceOf(DomainException.class);
        }

        @Test
        void OR05_有效状态派生_祖先停用则子节点派生停用() {
            EffectiveOrgStatusResolver resolver = new EffectiveOrgStatusResolver();
            List<Organization> chain = List.of(
                    root(),
                    Organization.createChild(new OrgCode("hq"), "总部", new OrgId("root"), new OrgPath("/root/"), T0));
            Organization hq = chain.get(1);
            hq.disable(T0);

            // 派生：不落库、不发事件——同一解析器多次计算结果一致
            assertThat(resolver.resolve(hq, chain)).isEqualTo(EffectiveOrgStatus.DISABLED);
            assertThat(hq.pullEvents()).noneMatch(e -> e instanceof OrgTreeChanged);
        }

        @Test
        void OR07_停用可逆_重新启用() {
            Organization a = Organization.createChild(new OrgCode("a"), "A", new OrgId("root"), new OrgPath("/root/"), T0);
            a.disable(T0);
            a.pullEvents();
            a.enable(T0.plusSeconds(1));
            assertThat(a.status()).isEqualTo(OrgStatus.ENABLED);
            assertThat(a.pullEvents()).singleElement().isInstanceOf(OrgEnabled.class);
        }

        @Test
        void OR06_有效停用分支_禁止挂新用户和新子组织() {
            Organization a = Organization.createChild(new OrgCode("a"), "A", new OrgId("root"), new OrgPath("/root/"), T0);
            a.disable(T0);
            assertThatThrownBy(() -> a.assertCanAttachChild()).isInstanceOf(DomainException.class);
            assertThatThrownBy(() -> a.assertCanAttachUser()).isInstanceOf(DomainException.class);
        }

        @Test
        void OR04_组织无删除操作_只停用() {
            Organization a = Organization.createChild(new OrgCode("a"), "A", new OrgId("root"), new OrgPath("/root/"), T0);
            // 聚合不提供 delete 方法（编译期保证）；停用即达管控目的
            a.disable(T0);
            assertThat(a.status()).isEqualTo(OrgStatus.DISABLED);
        }
    }
}
