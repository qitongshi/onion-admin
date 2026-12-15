package com.onion.org.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 内存组织仓储（测试替身）。 */
class InMemoryOrgRepository implements OrganizationRepository {

    private final Map<OrgId, Organization> store = new LinkedHashMap<>();

    @Override public Optional<Organization> findById(OrgId id) { return Optional.ofNullable(store.get(id)); }
    @Override public Optional<Organization> ofCode(OrgCode code) {
        return store.values().stream().filter(o -> o.code().equals(code)).findFirst();
    }
    @Override public List<Organization> subtree(OrgPath path) {
        return store.values().stream().filter(o -> o.path().value().startsWith(path.value())).toList();
    }
    @Override public void save(Organization org) { store.put(org.id(), org); }
}
