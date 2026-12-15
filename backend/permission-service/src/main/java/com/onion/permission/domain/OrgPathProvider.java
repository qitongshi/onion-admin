package com.onion.permission.domain;

/**
 * 组织路径提供端口（防腐层）：按 OrgId 返回物化路径。
 * 由基础设施层经 OHS 从组织上下文获取，本上下文不依赖 org-service 模块。
 */
public interface OrgPathProvider {
    String pathOf(String orgId);
}
