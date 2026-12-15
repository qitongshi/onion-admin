package com.onion.permission.domain;

import java.util.List;
import java.util.Optional;

/** 菜单仓储接口（domain 层定义）。 */
public interface MenuRepository {
    Optional<Menu> findById(MenuId id);
    List<Menu> childrenOf(MenuId parentId);
    void save(Menu menu);
}
