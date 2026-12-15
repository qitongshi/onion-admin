package com.onion.org.domain;

import com.onion.common.domain.AggregateRoot;
import com.onion.common.domain.DomainException;
import com.onion.org.domain.event.OrgCreated;
import com.onion.org.domain.event.OrgDisabled;
import com.onion.org.domain.event.OrgEnabled;
import com.onion.org.domain.event.OrgMoved;
import com.onion.org.domain.event.OrgTreeChanged;

import java.time.Instant;

/**
 * 组织聚合根（组织上下文）：单父树形节点、物化路径、可逆停用。
 *
 * 不变量（同源 doc/domain-model-iam.md）：
 * I-O1 OrgCode 全局唯一
 * I-O2 唯一根；根不可移动、不可停用
 * I-O3 单父无环；移动重算子树路径（领域服务单事务）
 * I-O4 OrgPath 与祖先链一致
 * I-O5 无删除操作：组织只有停用，停用可逆
 * I-O6 effectiveStatus 派生（本节点∧祖先）：有效停用分支禁挂新子组织与新用户
 */
public class Organization extends AggregateRoot {

    private final OrgId id;
    private final OrgCode code;
    private final String name;
    private final OrgType type;
    private final OrgId parentId;   // 根机构为 null
    private final boolean root;
    private OrgPath path;
    private OrgStatus status = OrgStatus.ENABLED;

    private Organization(OrgId id, OrgCode code, String name, OrgType type,
                         OrgId parentId, OrgPath path, boolean root) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.type = type;
        this.parentId = parentId;
        this.path = path;
        this.root = root;
    }

    /** 创建唯一根机构。 */
    public static Organization createRoot(OrgCode code, String name, Instant now) {
        Organization o = new Organization(new OrgId(code.value()), code, name,
                OrgType.GROUP, null, new OrgPath("/" + code.value() + "/"), true);
        o.record(new OrgCreated(o.id, now));
        return o;
    }

    /** 创建子机构：路径 = 父路径 + 本级编码。 */
    public static Organization createChild(OrgCode code, String name, OrgId parentId,
                                           OrgPath parentPath, Instant now) {
        Organization o = new Organization(new OrgId(code.value()), code, name,
                OrgType.DEPARTMENT, parentId, parentPath.child(code.value()), false);
        o.record(new OrgCreated(o.id, now));
        return o;
    }

    /** 领域服务调用：移动后重算自身路径。isSubNode=false 用于子孙路径级联重算。 */
    void relocate(OrgId newParentId, OrgPath newPath, Instant now, boolean emitTreeChanged) {
        if (root) {
            throw new DomainException("ROOT_IMMUTABLE", "根机构不可移动");
        }
        this.path = newPath;
        record(new OrgMoved(id, newPath, now));
        if (emitTreeChanged) {
            // 树结构变更：驱动数据范围快照失效
            record(new OrgTreeChanged(id, now));
        }
    }

    void relocate(OrgId newParentId, OrgPath newPath, Instant now) {
        relocate(newParentId, newPath, now, false);
    }

    /** I-O2：根不可停用；停用可逆（I-O5）。 */
    public void disable(Instant now) {
        if (root) {
            throw new DomainException("ROOT_IMMUTABLE", "根机构不可停用");
        }
        if (status == OrgStatus.DISABLED) {
            return;
        }
        status = OrgStatus.DISABLED;
        record(new OrgDisabled(id, now));
    }

    public void enable(Instant now) {
        if (status == OrgStatus.ENABLED) {
            return;
        }
        status = OrgStatus.ENABLED;
        record(new OrgEnabled(id, now));
    }

    /** I-O6：有效停用分支禁止挂新子组织/新用户。 */
    public void assertCanAttachChild() {
        if (status == OrgStatus.DISABLED) {
            throw new DomainException("ORG_EFFECTIVELY_DISABLED", "有效停用分支禁止挂新子组织");
        }
    }

    public void assertCanAttachUser() {
        if (status == OrgStatus.DISABLED) {
            throw new DomainException("ORG_EFFECTIVELY_DISABLED", "有效停用分支禁止挂新用户");
        }
    }

    public OrgId id() { return id; }
    public OrgCode code() { return code; }
    public String name() { return name; }
    public OrgType type() { return type; }
    public OrgId parentId() { return parentId; }
    public OrgPath path() { return path; }
    public OrgStatus status() { return status; }
    public boolean isRoot() { return root; }
}
