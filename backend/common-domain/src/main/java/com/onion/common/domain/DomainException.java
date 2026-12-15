package com.onion.common.domain;

/**
 * 领域异常：违反不变量/业务规则时抛出。
 * code 与统一语言错误口径对齐。
 */
public class DomainException extends RuntimeException {

    private final String code;

    public DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
