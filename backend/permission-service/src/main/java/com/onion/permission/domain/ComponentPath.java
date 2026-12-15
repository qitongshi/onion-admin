package com.onion.permission.domain;

/** 组件路径（值对象）。 */
public record ComponentPath(String value) {
    public ComponentPath { if (value == null || value.isBlank()) throw new IllegalArgumentException("组件路径不能为空"); }
}
