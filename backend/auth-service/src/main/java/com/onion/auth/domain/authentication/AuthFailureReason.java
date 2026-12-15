package com.onion.auth.domain.authentication;

/** 认证失败原因（仅审计/内网可见，对外统一模糊为"认证失败"）。 */
public enum AuthFailureReason {
    ACCOUNT_NOT_USABLE, ACCOUNT_LOCKED, BAD_CREDENTIALS, CREDENTIALS_EXPIRED, USER_NOT_FOUND
}
