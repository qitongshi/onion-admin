package com.onion.auth.domain.authentication;

import com.onion.auth.domain.session.SessionState;
import com.onion.auth.domain.user.User;
import com.onion.auth.domain.user.UserId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** AuthenticationService 三阶段流程规格（同源 doc/test-strategy-iam.md：AU-01~AU-09）。 */
@DisplayName("认证三阶段流程")
class AuthenticationServiceTest {

    static final Instant T0 = Instant.parse("2026-12-15T11:30:00Z");
    static final String RAW = "Abcd1234!x";

    static User user = User.create(
            new com.onion.auth.domain.user.Username("qitong"),
            new com.onion.auth.domain.user.Email("qt@example.com"),
            new com.onion.auth.domain.user.Mobile("13800138000"),
            new com.onion.auth.domain.user.PlainTextPassword(RAW),
            FixedHasher.INSTANCE, T0);

    // 固定哈希器（测试替身，与 UserTest 同口径）
    static class FixedHasher implements com.onion.auth.domain.user.CredentialHasher {
        static final FixedHasher INSTANCE = new FixedHasher();

        @Override
        public com.onion.auth.domain.user.PasswordCredential hash(
                com.onion.auth.domain.user.PlainTextPassword raw, Instant now) {
            return new com.onion.auth.domain.user.PasswordCredential(
                    "fixed:" + raw.value(), "salt", "FIXED", now, null);
        }

        @Override
        public boolean matches(com.onion.auth.domain.user.PlainTextPassword raw,
                               com.onion.auth.domain.user.PasswordCredential stored) {
            return stored.hash().equals("fixed:" + raw.value());
        }
    }

    static class StubUserRepo implements UserRepository {
        User user;
        StubUserRepo(User user) { this.user = user; }
        @Override public Optional<User> findByLoginIdentifier(LoginIdentifier identifier) {
            if (user == null) return Optional.empty();
            return switch (identifier.kind()) {
                case USERNAME -> user.username().value().equals(identifier.value()) ? Optional.of(user) : Optional.empty();
                case EMAIL -> user.email() != null && user.email().value().equals(identifier.value()) ? Optional.of(user) : Optional.empty();
                case MOBILE -> user.mobile() != null && user.mobile().value().equals(identifier.value()) ? Optional.of(user) : Optional.empty();
            };
        }
        @Override public void save(User user) { this.user = user; }
    }

    static class StubSessionRepo implements com.onion.auth.domain.session.SessionRepository {
        com.onion.auth.domain.session.SessionState session;
        @Override public Optional<com.onion.auth.domain.session.SessionState> ofId(
                com.onion.auth.domain.session.SessionId id) { return Optional.empty(); }
        @Override public java.util.List<com.onion.auth.domain.session.SessionState> activeSessionsOf(UserId userId) {
            return session == null ? java.util.List.of() : java.util.List.of(session);
        }
        @Override public void save(com.onion.auth.domain.session.SessionState s) { this.session = s; }
    }

    static AuthenticationService service(User user) {
        return new AuthenticationService(new StubUserRepo(user), FixedHasher.INSTANCE,
                new StubSessionRepo(), new RecordingAudit(), java.time.Clock.fixed(T0, java.time.ZoneOffset.UTC), 5L);
    }

    static LoginIdentifier byUsername() {
        return LoginIdentifier.username("qitong");
    }

    static com.onion.auth.domain.user.PlainTextPassword correct() {
        return new com.onion.auth.domain.user.PlainTextPassword(RAW);
    }

    @Test
    @DisplayName("AU-01/02 锁定用户：预检先于凭证比对，正确密码也拒绝且不验密码")
    void lockedPrecheck() {
        User u = User.create(
                new com.onion.auth.domain.user.Username("qitong"),
                null, null,
                new com.onion.auth.domain.user.PlainTextPassword(RAW), FixedHasher.INSTANCE, T0);
        for (int i = 0; i < 5; i++) u.registerLoginFailure(T0, com.onion.auth.domain.user.LockoutPolicy.DEFAULT);
        u.pullEvents();

        AuthenticationResult result = service(u).authenticate(byUsername(), correct());

        assertThat(result.outcome()).isEqualTo(AuthOutcome.FAILED);
        assertThat(result.internalReason()).isEqualTo(AuthFailureReason.ACCOUNT_LOCKED);
        assertThat(u.failureCount()).isEqualTo(5); // 失败计数未被本次尝试改变
    }

    @Test
    @DisplayName("AU-03 停用用户：ACCOUNT_NOT_USABLE")
    void disabledPrecheck() {
        User u = User.create(
                new com.onion.auth.domain.user.Username("qitong"),
                null, null,
                new com.onion.auth.domain.user.PlainTextPassword(RAW), FixedHasher.INSTANCE, T0);
        u.disable(T0);

        AuthenticationResult result = service(u).authenticate(byUsername(), correct());

        assertThat(result.internalReason()).isEqualTo(AuthFailureReason.ACCOUNT_NOT_USABLE);
    }

    @Test
    @DisplayName("AU-05 用户不存在：对外统一失败，审计记 USER_NOT_FOUND（防枚举）")
    void userNotFound() {
        RecordingAudit audit = new RecordingAudit();
        AuthenticationService svc = new AuthenticationService(
                new StubUserRepo(null), FixedHasher.INSTANCE, new StubSessionRepo(),
                audit, java.time.Clock.fixed(T0, java.time.ZoneOffset.UTC), 5L);

        AuthenticationResult result = svc.authenticate(byUsername(), correct());

        assertThat(result.outcome()).isEqualTo(AuthOutcome.FAILED);
        assertThat(result.publicMessage()).isEqualTo("认证失败");
        assertThat(audit.records()).singleElement()
                .extracting("reason").isEqualTo(AuthFailureReason.USER_NOT_FOUND);
    }

    @Test
    @DisplayName("AU-06 成功：产出主体快照、开会话、计数清零")
    void success() {
        User u = User.create(
                new com.onion.auth.domain.user.Username("qitong"),
                null, null,
                new com.onion.auth.domain.user.PlainTextPassword(RAW), FixedHasher.INSTANCE, T0);
        u.registerLoginFailure(T0, com.onion.auth.domain.user.LockoutPolicy.DEFAULT); // 先制造一次失败

        AuthenticationResult result = service(u).authenticate(byUsername(), correct());

        assertThat(result.outcome()).isEqualTo(AuthOutcome.SUCCESS);
        assertThat(result.principal().userId()).isEqualTo(u.id());
        assertThat(result.principal().authMethod()).isEqualTo(AuthMethod.PASSWORD);
        assertThat(result.token()).isNotNull();
        assertThat(u.failureCount()).isZero();
    }

    @Test
    @DisplayName("AU-09 三凭证任一登录：username / email / mobile")
    void threeIdentifiers() {
        AuthenticationResult byName = service(user).authenticate(byUsername(), correct());
        AuthenticationResult byEmail = service(user).authenticate(LoginIdentifier.email("qt@example.com"), correct());
        AuthenticationResult byMobile = service(user).authenticate(LoginIdentifier.mobile("13800138000"), correct());

        assertThat(byName.outcome()).isEqualTo(AuthOutcome.SUCCESS);
        assertThat(byEmail.outcome()).isEqualTo(AuthOutcome.SUCCESS);
        assertThat(byMobile.outcome()).isEqualTo(AuthOutcome.SUCCESS);
    }

    @Test
    @DisplayName("凭证错误：BAD_CREDENTIALS 且登记失败计数")
    void badCredentials() {
        User u = User.create(
                new com.onion.auth.domain.user.Username("qitong"),
                null, null,
                new com.onion.auth.domain.user.PlainTextPassword(RAW), FixedHasher.INSTANCE, T0);

        AuthenticationResult result = service(u).authenticate(byUsername(),
                new com.onion.auth.domain.user.PlainTextPassword("WrongPass123!"));

        assertThat(result.internalReason()).isEqualTo(AuthFailureReason.BAD_CREDENTIALS);
        assertThat(u.failureCount()).isEqualTo(1);
    }
}
