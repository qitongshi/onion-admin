package com.onion.auth.domain.authentication;

import com.onion.auth.domain.user.User;

import java.util.Optional;

/** 用户仓储接口（认证上下文视角，domain 层定义）。 */
public interface UserRepository {
    Optional<User> findByLoginIdentifier(LoginIdentifier identifier);
    void save(User user);
}
