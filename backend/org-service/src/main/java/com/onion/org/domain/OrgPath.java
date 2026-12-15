package com.onion.org.domain;

import com.onion.common.domain.DomainException;

/** 物化路径（值对象）：唯一索引，子树前缀匹配。 */
public record OrgPath(String value) {
    public OrgPath {
        if (value == null || !value.startsWith("/") || !value.endsWith("/")) {
            throw new DomainException("ORG_PATH_INVALID", "机构路径必须以 / 开头和结尾");
        }
    }
    /** 子路径拼接：/root/ + hq → /root/hq/ */
    public OrgPath child(String code) { return new OrgPath(value + code + "/"); }
    public boolean isAncestorOrSelfOf(OrgPath other) { return other.value().startsWith(value); }
}
