package com.onion.permission.domain;

import java.util.List;

/**
 * 数据范围解析器（领域服务）：按角色规则 + 用户组织路径解析可见范围。
 * 默认 SELF（仅本人），不得越权返回本组织数据（I-R4）。
 */
public class DataScopeResolver {

    private final OrgPathProvider orgPathProvider;

    public DataScopeResolver(OrgPathProvider orgPathProvider) {
        this.orgPathProvider = orgPathProvider;
    }

    public DataScopeResult resolve(DataScopeRule rule, String userId, String userOrgPath) {
        if (rule == null) {
            return DataScopeResult.self();
        }
        return switch (rule.type()) {
            case SELF -> DataScopeResult.self();
            case ORG -> new DataScopeResult(DataScopeType.ORG, List.of(userOrgPath), List.of(), false);
            case ORG_AND_CHILD -> new DataScopeResult(
                    DataScopeType.ORG_AND_CHILD, List.of(userOrgPath), List.of(), true);
            case CUSTOM -> new DataScopeResult(
                    DataScopeType.CUSTOM, List.of(), List.copyOf(rule.customOrgs()), false);
        };
    }
}
