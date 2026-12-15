package com.onion.permission.domain;

/**
 * 用户标识（访问控制上下文本地标识，跨上下文引用）。
 *
 * 遵循"跨上下文只传标识"：本上下文持有 UserId 的本地值对象，
 * 与身份上下文的 UserId 语义同源统一语言，通过 ACL 映射，不形成模块编译依赖。
 */
public record UserId(String value) {
    public UserId {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("UserId 不能为空");
    }
}
