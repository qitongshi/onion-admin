package com.onion.org.domain;

import com.onion.common.domain.DomainException;
import com.onion.org.domain.event.OrgTreeChanged;

import java.time.Instant;
import java.util.List;

/**
 * 组织树领域服务：防环校验与子树路径重算（I-O3），单事务完成。
 */
public class OrgTreeService {

    private final OrganizationRepository repository;

    public OrgTreeService(OrganizationRepository repository) {
        this.repository = repository;
    }

    /**
     * 移动节点：新父不能是自己或自己的后代（防环）；移动后自身与子孙路径级联重算。
     */
    public void move(OrgId orgId, OrgId newParentId, Instant now) {
        Organization org = repository.findById(orgId)
                .orElseThrow(() -> new DomainException("ORG_NOT_FOUND", "机构不存在"));
        if (org.isRoot()) {
            throw new DomainException("ROOT_IMMUTABLE", "唯一根机构不可移动");
        }
        if (orgId.equals(newParentId)) {
            throw new DomainException("ORG_CYCLE", "不能将机构移动到自身之下（形成环）");
        }

        OrgPath newBase;
        if (newParentId == null) {
            throw new DomainException("ORG_ROOT_VIOLATION", "禁止把某节点移动成为新根");
        } else {
            Organization parent = repository.findById(newParentId)
                    .orElseThrow(() -> new DomainException("ORG_NOT_FOUND", "父机构不存在"));
            // 防环：新父若是本节点的后代（路径以本节点路径为前缀），则形成环
            if (org.path().isAncestorOrSelfOf(parent.path())) {
                throw new DomainException("ORG_CYCLE", "不能将机构移动到自己的后代之下（形成环）");
            }
            newBase = parent.path();
        }

        OrgPath oldPath = org.path();
        String code = org.code().value();
        OrgPath selfNewPath = newBase.child(code);
        org.relocate(newParentId, selfNewPath, now, true); // 被移动节点发布 OrgTreeChanged
        repository.save(org);

        // 子孙路径级联重算：/old/... → /new/...
        for (Organization child : repository.subtree(oldPath)) {
            if (child.id().equals(orgId)) continue;
            String suffix = child.path().value().substring(oldPath.value().length());
            child.relocate(child.parentId(), new OrgPath(selfNewPath.value() + suffix), now);
            repository.save(child);
        }
    }
}
