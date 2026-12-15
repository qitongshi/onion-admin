package com.onion.auth.domain.user;

import java.time.Instant;

/**
 * 凭证哈希器（统一语言：CredentialHasher，领域接口）。
 * 对应 Spring Security PasswordEncoder 的领域化语义；实现放基础设施层。
 */
public interface CredentialHasher {

    PasswordCredential hash(PlainTextPassword raw, Instant now);

    boolean matches(PlainTextPassword raw, PasswordCredential stored);
}
