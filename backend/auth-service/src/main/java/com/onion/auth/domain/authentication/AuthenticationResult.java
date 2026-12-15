package com.onion.auth.domain.authentication;

/** 认证结果：内外有别的失败口径（防枚举）。 */
public record AuthenticationResult(AuthOutcome outcome, AuthenticatedPrincipal principal,
                                   AuthToken token, AuthFailureReason internalReason) {

    /** 对外消息：任何失败统一为"认证失败"，不泄露具体原因。 */
    public String publicMessage() {
        return outcome == AuthOutcome.SUCCESS ? "认证成功" : "认证失败";
    }
}
