package com.onion.permission.domain;

import com.onion.common.domain.DomainException;

import java.util.List;

/**
 * 数据范围规则（值对象，不可变）：默认 SELF 仅本人，不得返回本组织数据（I-R4）。
 * CUSTOM 指定组织集合，精确匹配、不展开子树。
 */
public record DataScopeRule(DataScopeType type, List<String> customOrgs) {

    public DataScopeRule {
        if (type == null) throw new DomainException("DATA_SCOPE_INVALID", "数据范围类型不能为空");
        if (type == DataScopeType.CUSTOM && (customOrgs == null || customOrgs.isEmpty())) {
            throw new DomainException("DATA_SCOPE_INVALID", "CUSTOM 数据范围必须指定至少一个组织");
        }
        customOrgs = customOrgs == null ? List.of() : List.copyOf(customOrgs);
    }

    public static DataScopeRule self() { return new DataScopeRule(DataScopeType.SELF, List.of()); }
    public static DataScopeRule org() { return new DataScopeRule(DataScopeType.ORG, List.of()); }
    public static DataScopeRule orgAndChild() { return new DataScopeRule(DataScopeType.ORG_AND_CHILD, List.of()); }
    public static DataScopeRule custom(List<String> orgs) { return new DataScopeRule(DataScopeType.CUSTOM, orgs); }
}
