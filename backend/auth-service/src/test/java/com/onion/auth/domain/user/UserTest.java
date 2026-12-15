package com.onion.auth.domain.user;

import com.onion.auth.domain.user.event.PasswordChanged;
import com.onion.auth.domain.user.event.UserCreated;
import com.onion.auth.domain.user.event.UserDisabled;
import com.onion.auth.domain.user.event.UserEnabled;
import com.onion.auth.domain.user.event.UserLocked;
import com.onion.auth.domain.user.event.UserUnlocked;
import com.onion.common.domain.DomainEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * User 聚合行为规格（同源 doc/test-strategy-iam.md：US-01~US-11）。
 * US-03（登录标识唯一性）为仓储集成测试，本单元层不覆盖。
 */
@DisplayName("用户聚合")
class UserTest {

    static final Instant T0 = Instant.parse("2026-12-15T10:00:00Z");
    static final LockoutPolicy POLICY = LockoutPolicy.DEFAULT; // 5次 / 30分钟
    static final LockoutPolicy STRICT = new LockoutPolicy(3, Duration.ofMinutes(10));

    /** 固定哈希实现：测试替身，验证策略可替换（AU-08 同口径）。 */
    static final CredentialHasher FIXED_HASHER = new CredentialHasher() {
        @Override
        public PasswordCredential hash(PlainTextPassword raw, java.time.Instant now) {
            return new PasswordCredential("fixed:" + raw.value(), "salt", "FIXED", now, null);
        }

        @Override
        public boolean matches(PlainTextPassword raw, PasswordCredential stored) {
            return stored.hash().equals("fixed:" + raw.value());
        }
    };

    static final PlainTextPassword STRONG = new PlainTextPassword("Abcd1234!x");
    static final PlainTextPassword WEAK = new PlainTextPassword("123");

    private User activeUser() {
        return User.create(
                new Username("qitong"),
                new Email("qt@example.com"),
                new Mobile("13800138000"),
                STRONG,
                FIXED_HASHER,
                T0);
    }

    @Nested
    @DisplayName("US-01/02 创建")
    class Creation {

        @Test
        void US01_创建即启用并发布UserCreated() {
            User user = User.create(
                    new Username("qitong"),
                    new Email("qt@example.com"),
                    new Mobile("13800138000"),
                    STRONG, FIXED_HASHER, T0);

            assertThat(user.status()).isEqualTo(UserStatus.ACTIVE);
            List<DomainEvent> events = user.pullEvents();
            assertThat(events).singleElement().isInstanceOf(UserCreated.class);
            UserCreated created = (UserCreated) events.get(0);
            assertThat(created.userId()).isEqualTo(user.id());
            assertThat(created.occurredAt()).isEqualTo(T0);
        }

        @Test
        void US02_仅用户名也可创建_三凭证至少其一() {
            User user = User.create(
                    new Username("only-username"),
                    null, null,
                    STRONG, FIXED_HASHER, T0);

            assertThat(user.status()).isEqualTo(UserStatus.ACTIVE);
        }

        @Test
        void 三凭证全空_创建被拒() {
            assertThatThrownBy(() ->
                    User.create(null, null, null,
                            STRONG, FIXED_HASHER, T0))
                    .isInstanceOf(com.onion.common.domain.DomainException.class)
                    .hasMessageContaining("登录标识");
        }
    }

    @Nested
    @DisplayName("US-04/05 登录标识不可变与换绑")
    class Identifier {

        @Test
        void US04_用户名不可变() {
            User user = activeUser();
            // 不存在修改用户名的行为；任意操作后用户名保持原值
            user.changeEmail(new Email("new@example.com"));
            assertThat(user.username()).isEqualTo(new Username("qitong"));
        }

        @Test
        void US05_换绑未占用手机号_凭证不受影响() {
            User user = activeUser();
            PasswordCredential before = user.credential();
            user.changeMobile(new Mobile("13900139000"));
            assertThat(user.mobile()).isEqualTo(new Mobile("13900139000"));
            assertThat(user.credential()).isEqualTo(before);
        }
    }

    @Nested
    @DisplayName("US-06 密码复杂度")
    class CredentialChange {

        @Test
        void US06_弱密码变更被拒() {
            User user = activeUser();
            assertThatThrownBy(() -> user.changePassword(WEAK, FIXED_HASHER, T0))
                    .isInstanceOf(com.onion.common.domain.DomainException.class)
                    .hasMessageContaining("密码");
        }

        @Test
        void US11_密码哈希绝不进事件载荷() {
            User user = activeUser();
            user.pullEvents(); // 清空创建时事件，聚焦本次行为
            user.changePassword(new PlainTextPassword("NewPass1234!"), FIXED_HASHER, T0);
            List<DomainEvent> events = user.pullEvents();
            assertThat(events).hasSize(1);
            DomainEvent event = events.get(0);
            assertThat(event).isInstanceOf(PasswordChanged.class);
            String payload = event.toString();
            assertThat(payload).doesNotContain(user.credential().hash());
            assertThat(payload).doesNotContain("salt");
        }
    }

    @Nested
    @DisplayName("US-07 锁定与解锁")
    class Lockout {

        @Test
        void US07_连续失败达阈值_锁定并发布UserLocked() {
            User user = activeUser();
            for (int i = 0; i < POLICY.maxFailures(); i++) {
                user.registerLoginFailure(T0, POLICY);
            }
            assertThat(user.status()).isEqualTo(UserStatus.LOCKED);
            assertThat(user.lockedUntil()).isEqualTo(T0.plus(POLICY.lockDuration()));
            assertThat(user.pullEvents()).anyMatch(e -> e instanceof UserLocked);
        }

        @Test
        void 到期自动恢复_ACTIVE_发布UserUnlocked() {
            User user = activeUser();
            for (int i = 0; i < POLICY.maxFailures(); i++) {
                user.registerLoginFailure(T0, POLICY);
            }
            user.pullEvents();
            Instant afterLock = T0.plus(POLICY.lockDuration()).plusSeconds(1);

            assertThat(user.canAuthenticate(afterLock)).isTrue();
            assertThat(user.status()).isEqualTo(UserStatus.ACTIVE);
            assertThat(user.pullEvents()).anyMatch(e -> e instanceof UserUnlocked);
        }

        @Test
        void 锁定期内_不能登录() {
            User user = activeUser();
            for (int i = 0; i < POLICY.maxFailures(); i++) {
                user.registerLoginFailure(T0, POLICY);
            }
            assertThat(user.canAuthenticate(T0.plusSeconds(1))).isFalse();
        }

        @Test
        void 管理员提前解锁() {
            User user = activeUser();
            for (int i = 0; i < POLICY.maxFailures(); i++) {
                user.registerLoginFailure(T0, POLICY);
            }
            user.pullEvents();
            user.unlock(T0.plusSeconds(30));
            assertThat(user.status()).isEqualTo(UserStatus.ACTIVE);
            assertThat(user.failureCount()).isZero();
            assertThat(user.pullEvents()).anyMatch(e -> e instanceof UserUnlocked);
        }

        @Test
        void 自定义阈值_STRICT_策略生效() {
            User user = activeUser();
            for (int i = 0; i < STRICT.maxFailures() - 1; i++) {
                user.registerLoginFailure(T0, STRICT);
            }
            assertThat(user.status()).isEqualTo(UserStatus.ACTIVE);
            user.registerLoginFailure(T0, STRICT); // 第 3 次
            assertThat(user.status()).isEqualTo(UserStatus.LOCKED);
        }
    }

    @Nested
    @DisplayName("US-08/09/10 状态机")
    class StatusMachine {

        @Test
        void US08_停用_发布UserDisabled() {
            User user = activeUser();
            user.disable(T0);
            assertThat(user.status()).isEqualTo(UserStatus.DISABLED);
            assertThat(user.pullEvents()).anyMatch(e -> e instanceof UserDisabled);
        }

        @Test
        void US09_停用可逆_重新启用() {
            User user = activeUser();
            user.disable(T0);
            user.pullEvents();
            user.enable(T0);
            assertThat(user.status()).isEqualTo(UserStatus.ACTIVE);
            assertThat(user.pullEvents()).anyMatch(e -> e instanceof UserEnabled);
        }

        @Test
        void US10_非法迁移_DISABLED不能锁定() {
            User user = activeUser();
            user.disable(T0);
            assertThatThrownBy(() -> user.registerLoginFailure(T0, POLICY))
                    .isInstanceOf(com.onion.common.domain.DomainException.class);
        }

        @Test
        void 停用用户不能登录() {
            User user = activeUser();
            user.disable(T0);
            assertThat(user.canAuthenticate(T0)).isFalse();
        }

        @Test
        void 激活用户可登录() {
            assertThat(activeUser().canAuthenticate(T0)).isTrue();
        }
    }
}
