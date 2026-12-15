package com.onion.common.domain;

/**
 * 规约：可组合的业务判定（统一语言 Specification）。
 */
public interface Specification<T> {

    boolean isSatisfiedBy(T candidate);

    default Specification<T> and(Specification<T> other) {
        return t -> this.isSatisfiedBy(t) && other.isSatisfiedBy(t);
    }
}
