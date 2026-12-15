package com.onion.permission.domain;

import com.onion.common.domain.DomainException;

import java.time.Instant;

/** 菜单树领域服务：单父无环校验与移动。 */
public class MenuTreeService {

    private final MenuRepository repository;

    public MenuTreeService(MenuRepository repository) {
        this.repository = repository;
    }

    /** 移动节点：新父不能是自己或自己的后代（防环）。 */
    public void move(MenuId menuId, MenuId newParentId, Instant now) {
        Menu menu = repository.findById(menuId)
                .orElseThrow(() -> new DomainException("MENU_NOT_FOUND", "菜单不存在"));
        if (menuId.equals(newParentId)) {
            throw new DomainException("MENU_CYCLE", "不能把菜单移动到自身之下（形成环）");
        }
        if (newParentId != null) {
            Menu cursor = repository.findById(newParentId).orElse(null);
            int guard = 0;
            while (cursor != null && guard++ < 1000) {
                if (cursor.id().equals(menuId)) {
                    throw new DomainException("MENU_CYCLE", "不能把菜单移动到自己的后代之下（形成环）");
                }
                cursor = cursor.parentId() == null ? null : repository.findById(cursor.parentId()).orElse(null);
            }
        }
        menu.changeParent(newParentId, now);
        repository.save(menu);
    }
}
