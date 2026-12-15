package com.onion.auth.domain.user;

import com.onion.common.domain.DomainException;
import com.onion.common.domain.Specification;

/**
 * 密码复杂度规约（I-U2）：长度 >= 8 且至少包含大写/小写/数字/符号中的 3 类。
 * 参数可配置；默认实现即可满足通用后台要求。
 */
public class PasswordComplexitySpecification implements Specification<PlainTextPassword> {

    private final int minLength;
    private final int minCharClasses;

    public PasswordComplexitySpecification(int minLength, int minCharClasses) {
        this.minLength = minLength;
        this.minCharClasses = minCharClasses;
    }

    public static PasswordComplexitySpecification defaultPolicy() {
        return new PasswordComplexitySpecification(8, 3);
    }

    @Override
    public boolean isSatisfiedBy(PlainTextPassword candidate) {
        String value = candidate.value();
        if (value.length() < minLength) {
            return false;
        }
        int classes = 0;
        if (value.chars().anyMatch(Character::isUpperCase)) classes++;
        if (value.chars().anyMatch(Character::isLowerCase)) classes++;
        if (value.chars().anyMatch(Character::isDigit)) classes++;
        if (value.chars().anyMatch(c -> !Character.isLetterOrDigit(c))) classes++;
        return classes >= minCharClasses;
    }

    /** 供聚合内校验使用：不满足即抛领域异常（业务校验封装在领域对象内部）。 */
    public void check(PlainTextPassword candidate) {
        if (!isSatisfiedBy(candidate)) {
            throw new DomainException("PASSWORD_TOO_WEAK",
                    "密码不满足复杂度要求：长度至少 %d 位且含大小写/数字/符号中至少 %d 类"
                            .formatted(minLength, minCharClasses));
        }
    }
}
