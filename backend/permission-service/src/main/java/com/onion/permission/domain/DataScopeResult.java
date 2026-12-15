package com.onion.permission.domain;

import java.util.List;

/**
 * 数据范围解析结果（值对象）：供仓储/查询层裁剪数据。
 * - SELF：visibleOrgPaths 空，仅按用户本人过滤
 * - ORG / ORG_AND_CHILD：visibleOrgPaths 为锚点路径（子树由仓储前缀匹配展开）
 * - CUSTOM：customOrgIds 精确匹配，expandSubtree=false
 */
public record DataScopeResult(DataScopeType scopeType, List<String> visibleOrgPaths,
                              List<String> customOrgIds, boolean expandSubtree) {

    public DataScopeResult {
        visibleOrgPaths = visibleOrgPaths == null ? List.of() : List.copyOf(visibleOrgPaths);
        customOrgIds = customOrgIds == null ? List.of() : List.copyOf(customOrgIds);
    }

    public static DataScopeResult self() {
        return new DataScopeResult(DataScopeType.SELF, List.of(), List.of(), false);
    }
}
