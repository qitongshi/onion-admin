package com.onion.org.domain;

import com.onion.common.domain.DomainException;
import com.onion.org.domain.event.OrgTreeChanged;

import java.time.Instant;
import java.util.List;

/** 有效状态解析器（运行时派生，不落库、不发事件、不参与流转）。 */
public class EffectiveOrgStatusResolver {

    /**
     * effectiveStatus = 本节点状态 ∧ 沿路径全部祖先状态。
     * ancestors 按根→父顺序传入（不含本节点）。
     */
    public EffectiveOrgStatus resolve(Organization org, List<Organization> ancestors) {
        if (org.status() == OrgStatus.DISABLED) {
            return EffectiveOrgStatus.DISABLED;
        }
        boolean anyAncestorDisabled = ancestors.stream().anyMatch(a -> a.status() == OrgStatus.DISABLED);
        return anyAncestorDisabled ? EffectiveOrgStatus.DISABLED : EffectiveOrgStatus.ENABLED;
    }
}
