package com.onion.auth.domain.authentication;

import com.onion.auth.domain.session.SessionRepository;
import com.onion.auth.domain.session.SessionState;
import com.onion.auth.domain.user.CredentialHasher;
import com.onion.auth.domain.user.PlainTextPassword;
import com.onion.auth.domain.user.User;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * 认证领域服务（用户与会话上下文）：三阶段编排。
 *
 * 1. 加载用户（三凭证任一）——不存在则模糊失败（防枚举），原因只进审计
 * 2. 预检：账户状态（User.canAuthenticate，聚合内 I-U3）——先于凭证比对，不暴露凭证对错
 * 3. 凭证校验（CredentialHasher 策略，不进聚合）+ 失败计数（聚合内 I-U4）
 * 4. 后检：凭证过期（可选策略）
 * 5. 成功：计数清零、开会话、产出主体快照
 *
 * 对应 Spring Security 语义：ProviderManager + DaoAuthenticationProvider 的
 * pre/post authentication checks；本服务只编排，具体凭证比对委托策略接口。
 */
public class AuthenticationService {

    private static final String GENERIC_FAILURE = "认证失败";

    private final UserRepository users;
    private final CredentialHasher hasher;
    private final SessionRepository sessions;
    private final AuthenticationAudit audit;
    private final Clock clock;
    private final long initialPermissionVersion;
    private final com.onion.auth.domain.user.LockoutPolicy lockoutPolicy;

    public AuthenticationService(UserRepository users, CredentialHasher hasher,
                                 SessionRepository sessions, AuthenticationAudit audit,
                                 Clock clock, long initialPermissionVersion) {
        this(users, hasher, sessions, audit, clock, initialPermissionVersion,
                com.onion.auth.domain.user.LockoutPolicy.DEFAULT);
    }

    public AuthenticationService(UserRepository users, CredentialHasher hasher,
                                 SessionRepository sessions, AuthenticationAudit audit,
                                 Clock clock, long initialPermissionVersion,
                                 com.onion.auth.domain.user.LockoutPolicy lockoutPolicy) {
        this.users = users;
        this.hasher = hasher;
        this.sessions = sessions;
        this.audit = audit;
        this.clock = clock;
        this.initialPermissionVersion = initialPermissionVersion;
        this.lockoutPolicy = lockoutPolicy;
    }

    public AuthenticationResult authenticate(LoginIdentifier identifier, PlainTextPassword raw) {
        Instant now = clock.instant();
        Optional<User> found = users.findByLoginIdentifier(identifier);

        // 阶段 1：用户不存在 → 对外模糊失败（防枚举），原因只进审计
        if (found.isEmpty()) {
            audit.append(AuthFailureReason.USER_NOT_FOUND, AuthOutcome.FAILED, now);
            return failure(AuthFailureReason.USER_NOT_FOUND);
        }

        User user = found.get();

        // 阶段 2：预检（账户状态）——先于凭证比对
        if (!user.canAuthenticate(now)) {
            AuthFailureReason reason = user.status() == com.onion.auth.domain.user.UserStatus.DISABLED
                    ? AuthFailureReason.ACCOUNT_NOT_USABLE
                    : AuthFailureReason.ACCOUNT_LOCKED;
            audit.append(reason, AuthOutcome.FAILED, now);
            return failure(reason);
        }

        // 阶段 3：凭证校验（策略接口，不进聚合）
        if (!hasher.matches(raw, user.credential())) {
            user.registerLoginFailure(now, lockoutPolicy); // 聚合内计数与阈值锁定
            users.save(user);
            audit.append(AuthFailureReason.BAD_CREDENTIALS, AuthOutcome.FAILED, now);
            return failure(AuthFailureReason.BAD_CREDENTIALS);
        }

        // 阶段 4：后检（凭证过期，可选策略）
        if (user.credential().expiresAt() != null && !now.isBefore(user.credential().expiresAt())) {
            audit.append(AuthFailureReason.CREDENTIALS_EXPIRED, AuthOutcome.FAILED, now);
            return failure(AuthFailureReason.CREDENTIALS_EXPIRED);
        }

        // 阶段 5：成功——计数清零、开会话、主体快照
        user.registerLoginSuccess(now);
        users.save(user);
        SessionState session = SessionState.open(user.id(), initialPermissionVersion, now,
                java.time.Duration.ofHours(2));
        sessions.save(session);
        audit.append(null, AuthOutcome.SUCCESS, now);

        AuthenticatedPrincipal principal = new AuthenticatedPrincipal(
                user.id(), user.username().value(), user.status(), AuthMethod.PASSWORD, now);
        return new AuthenticationResult(AuthOutcome.SUCCESS, principal,
                new AuthToken(session.id(), user.id()), null);
    }

    private AuthenticationResult failure(AuthFailureReason reason) {
        return new AuthenticationResult(AuthOutcome.FAILED, null, null, reason);
    }
}
