package com.onion.permission.domain;

/** 路由路径（值对象）。 */
public record RoutePath(String value) {
    public RoutePath { if (value == null || !value.startsWith("/")) throw new IllegalArgumentException("路由路径必须以 / 开头"); }
}
