package com.onion.auth.domain.user;

import com.onion.auth.domain.user.event.PasswordChanged;
import com.onion.auth.domain.user.event.UserCreated;
import com.onion.auth.domain.user.event.UserDisabled;
import com.onion.auth.domain.user.event.UserEnabled;
import com.onion.auth.domain.user.event.UserLocked;
import com.onion.auth.domain.user.event.UserUnlocked;
import com.onion.common.domain.AggregateRoot;
import com.onion.common.domain.DomainException;

import java.time.Instant;

/**
 * 用户聚合根（用户与会话上下文）。
 *
 * 不变量（同源 doc/domain-model-iam.md）：
 * I-U1 三凭证至少其一非空、各自全局唯一（唯一性由仓储规约保证）
 * I-U2 密码复杂度（PasswordComplexitySpecification）
 * I-U3 仅 ACTIVE 且非锁定期可登录
 * I-U4 锁定计数：成功后清零；达阈值锁定
 * I-U5 凭证整体替换 + PasswordChanged 事件
 * I-U6 状态机：ACTIVE→{LOCKED,DISABLED}；LOCKED→ACTIVE；DISABLED→ACTIVE
 * I-U7 密码哈希不外泄（事件载荷只有标识）
 */
public class User extends AggregateRoot {

    private static final PasswordComplexitySpecification PASSWORD_POLICY =
            PasswordComplexitySpecification.defaultPolicy();

    private final UserId id;
    private final Username username;
    private Email email;
    private Mobile mobile;
    private PasswordCredential credential;
    private UserStatus status;
    private LockoutInfo lockout;

    private User(UserId id, Username username, Email email, Mobile mobile,
                PasswordCredential credential, UserStatus status, LockoutInfo lockout) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.mobile = mobile;
        this.credential = credential;
        this.status = status;
        this.lockout = lockout;
    }

    /**
     * 创建用户：管理员创建即 ACTIVE（无激活环节）。
     * 登录标识（username/email/mobile）至少其一非空（I-U1）；密码须满足复杂度（I-U2）。
     */
    public static User create(Username username, Email email, Mobile mobile,
                              PlainTextPassword password, CredentialHasher hasher,
                              Instant occurredAt) {
        if (email == null && mobile == null && username == null) {
            throw new DomainException("LOGIN_IDENTIFIER_REQUIRED", "登录标识至少需要 username/email/mobile 之一");
        }
        PASSWORD_POLICY.check(password);
        User user = new User(UserId.generate(), username, email, mobile,
                hasher.hash(password, occurredAt), UserStatus.ACTIVE, LockoutInfo.ZERO);
        user.record(new UserCreated(user.id, occurredAt));
        return user;
    }

    /** US-05 换绑手机（可空=解绑；唯一性由仓储规约保证）。 */
    public void changeMobile(Mobile newMobile) {
        this.mobile = newMobile;
    }

    /** 换绑邮箱（可空=解绑；唯一性由仓储规约保证）。 */
    public void changeEmail(Email newEmail) {
        this.email = newEmail;
    }

    /** I-U5：凭证整体替换，满足复杂度后发布 PasswordChanged（载荷只有标识，I-U7）。 */
    public void changePassword(PlainTextPassword newRaw, CredentialHasher hasher, Instant occurredAt) {
        PASSWORD_POLICY.check(newRaw);
        this.credential = hasher.hash(newRaw, occurredAt);
        record(new PasswordChanged(id, occurredAt));
    }

    /**
     * I-U4：登记一次登录失败。DISABLED 用户不适用锁定迁移（I-U6 非法流转拒绝）。
     * 达到策略阈值 → LOCKED + lockedUntil + UserLocked 事件。
     */
    public void registerLoginFailure(Instant now, LockoutPolicy policy) {
        requireStatus(UserStatus.ACTIVE, "已停用用户不适用锁定");
        LockoutInfo next = lockout.onFailure();
        if (next.failureCount() >= policy.maxFailures()) {
            this.lockout = next.locked(now.plus(policy.lockDuration()));
            this.status = UserStatus.LOCKED;
            record(new UserLocked(id, this.lockout.lockedUntil(), now));
        } else {
            this.lockout = next;
        }
    }

    /** 管理员提前解锁：清零计数，LOCKED→ACTIVE。 */
    public void unlock(Instant now) {
        requireStatus(UserStatus.LOCKED, "仅锁定用户可解锁");
        this.lockout = lockout.reset();
        this.status = UserStatus.ACTIVE;
        record(new UserUnlocked(id, now));
    }

    /** US-08 停用：可逆。 */
    public void disable(Instant occurredAt) {
        requireStatus(UserStatus.ACTIVE, "仅启用用户可停用");
        this.status = UserStatus.DISABLED;
        this.lockout = lockout.reset();
        record(new UserDisabled(id, occurredAt));
    }

    /** US-09 启用：停用可逆。 */
    public void enable(Instant occurredAt) {
        requireStatus(UserStatus.DISABLED, "仅停用用户可启用");
        this.status = UserStatus.ACTIVE;
        record(new UserEnabled(id, occurredAt));
    }

    /**
     * I-U3 登录资格判定（认证预检调用；预检先于凭证比对）。
     * 锁定到期在此惰性恢复（到期自动解锁）。
     */
    public boolean canAuthenticate(Instant now) {
        return switch (status) {
            case ACTIVE -> true;
            case LOCKED -> {
                if (lockout.lockedUntil() != null && !now.isBefore(lockout.lockedUntil())) {
                    this.lockout = lockout.reset();
                    this.status = UserStatus.ACTIVE;
                    record(new UserUnlocked(id, now));
                    yield true;
                }
                yield false;
            }
            case DISABLED -> false;
        };
    }

    /** 供认证流程登记成功登录：计数清零（I-U4）。 */
    public void registerLoginSuccess(Instant now) {
        if (status() == UserStatus.LOCKED) {
            unlock(now); // 到期/成功后解锁：LOCKED → ACTIVE，计数清零
            return;
        }
        this.lockout = lockout.reset();
    }

    private void requireStatus(UserStatus expected, String message) {
        if (this.status != expected) {
            throw new DomainException("ILLEGAL_STATUS_TRANSITION",
                    "%s（当前状态 %s，期望 %s）".formatted(message, this.status, expected));
        }
    }

    // ---- 只读访问（哈希不外泄：credential() 仅供基础设施持久化使用） ----

    public UserId id() {
        return id;
    }

    public Username username() {
        return username;
    }

    public Email email() {
        return email;
    }

    public Mobile mobile() {
        return mobile;
    }

    public UserStatus status() {
        return status;
    }

    public PasswordCredential credential() {
        return credential;
    }

    public Instant lockedUntil() {
        return lockout.lockedUntil();
    }

    public int failureCount() {
        return lockout.failureCount();
    }
}
