package com.onion.auth.domain.authentication;

/** 登录标识（三凭证任一）：类型 + 值。 */
public record LoginIdentifier(LoginIdentifierKind kind, String value) {

    public static LoginIdentifier username(String value) { return new LoginIdentifier(LoginIdentifierKind.USERNAME, value); }
    public static LoginIdentifier email(String value) { return new LoginIdentifier(LoginIdentifierKind.EMAIL, value); }
    public static LoginIdentifier mobile(String value) { return new LoginIdentifier(LoginIdentifierKind.MOBILE, value); }
}
