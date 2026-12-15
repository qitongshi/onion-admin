package com.onion.org.domain;

/** 机构标识（值对象）。 */
public record OrgId(String value) {
    public OrgId { if (value == null || value.isBlank()) throw new IllegalArgumentException("OrgId 不能为空"); }
}
