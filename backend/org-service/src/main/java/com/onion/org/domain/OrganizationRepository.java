package com.onion.org.domain;

import java.util.List;
import java.util.Optional;

/** 组织仓储接口（domain 层定义，infrastructure 实现）。 */
public interface OrganizationRepository {
    Optional<Organization> findById(OrgId id);
    Optional<Organization> ofCode(OrgCode code);
    List<Organization> subtree(OrgPath path);
    void save(Organization org);
}
