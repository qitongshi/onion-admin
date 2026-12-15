package com.onion.permission.domain;

/** 菜单标识（值对象）。 */
public record MenuId(String value) {
    public MenuId { if (value == null || value.isBlank()) throw new IllegalArgumentException("MenuId 不能为空"); }
}
