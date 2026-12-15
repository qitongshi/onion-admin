package com.onion.permission.domain;

/** 权限版本计数器（测试替身：模拟全局权限版本）。 */
class VersionCounter {
    private long value;
    VersionCounter(long initial) { this.value = initial; }
    void bump() { value++; }
    long value() { return value; }
}
