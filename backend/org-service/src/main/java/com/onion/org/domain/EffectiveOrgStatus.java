package com.onion.org.domain;

/** 有效状态（派生只读）：本节点 ∧ 祖先链状态；不落库、不发事件。 */
public enum EffectiveOrgStatus { ENABLED, DISABLED }
