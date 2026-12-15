package com.onion.permission.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 内存菜单仓储（测试替身）。 */
class InMemoryMenuRepository implements MenuRepository {
    private final Map<MenuId, Menu> store = new LinkedHashMap<>();
    @Override public Optional<Menu> findById(MenuId id) { return Optional.ofNullable(store.get(id)); }
    @Override public List<Menu> childrenOf(MenuId parentId) {
        return store.values().stream().filter(m -> java.util.Objects.equals(m.parentId(), parentId)).toList();
    }
    @Override public void save(Menu menu) { store.put(menu.id(), menu); }
}
