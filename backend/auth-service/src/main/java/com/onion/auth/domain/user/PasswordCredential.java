package com.onion.auth.domain.user;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

/**
 * 密码凭证（值对象，不可变）：哈希+盐+算法+更新时间+可选过期时间。
 * 变更即整体替换，不局部修改；哈希绝不对外暴露（DTO/事件/日志）。
 */
public record PasswordCredential(String hash, String salt, String algorithm,
                                 Instant updatedAt, Instant expiresAt) {

    public static PasswordCredential of(PlainTextPassword raw, CredentialHasher hasher, Instant now) {
        return hasher.hash(raw, now);
    }

    /** 生成随机盐（基础设施无关实现，供哈希器使用）。 */
    public static String randomSalt() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
