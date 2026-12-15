package com.onion.org.domain;

import com.onion.common.domain.DomainException;

/** 机构编码（值对象，全局唯一、创建后不可变）。 */
public record OrgCode(String value) {
    public OrgCode {
        if (value == null || value.isBlank()) throw new DomainException("ORG_CODE_INVALID", "机构编码不能为空");
    }
}
