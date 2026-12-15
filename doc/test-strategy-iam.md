# 测试策略概览 — 用户 / 角色 / 机构 / 认证

> TDD 之"红"：先写失败的测试，再实现转绿。测试命名与断言语义同源统一语言。

## 1. 分层策略

| 层 | 覆盖目标 | 占比 |
| --- | --- | --- |
| 领域层单元测试 | 聚合不变量、状态机、领域事件发布、规约 | ~70% |
| 仓储/应用集成测试 | 唯一性约束、跨聚合编排、事件消费 | ~25% |
| 验收测试（少量） | 登录、授权端到端用例 | ~5% |

## 2. 行为规格清单（Given-When-Then，先红后绿）

### 用户聚合（User）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| US-01 | 合法注册输入 | 注册新用户 | 状态为 PENDING_ACTIVATION，发布 UserRegistered |
| US-02 | PENDING_ACTIVATION 用户 | 激活 | 状态 ACTIVE，发布 UserActivated |
| US-03 | ACTIVE 用户 | 管理员停用 | 状态 DISABLED，发布 UserDisabled |
| US-04 | 任意状态用户 | 尝试修改 Username | 抛出领域异常（不可变，I-U1） |
| US-05 | 弱密码（如 "123"） | 变更凭证 | 抛出领域异常（I-U2 规约） |
| US-06 | 锁定计数=4 且再次认证失败 | 记录失败 | 置 LOCKED，lockedUntil=now+30min，发布 UserLocked（I-U4） |
| US-07 | 锁定期内用户 | 请求认证 | 拒绝并发布 UserBlockedByLockout（I-U3） |
| US-08 | 锁定期已过 | 请求认证且凭证正确 | 认证成功，计数清零，状态恢复 ACTIVE |
| US-09 | PENDING_ACTIVATION 用户 | 请求认证 | 拒绝（I-U3） |
| US-10 | ACTIVE 用户 | 变更凭证（合规密码） | 凭证整体替换，发布 UserPasswordChanged（I-U5） |
| US-11 | PENDING_ACTIVATION 用户 | 尝试锁定/停用 | 抛出领域异常（非法迁移，I-U6） |

### 认证流程（AuthenticationService，参考 Spring Security 语义）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| AU-01 | 锁定期内的 LOCKED 用户 + 正确密码 | 请求认证 | 拒绝（ACCOUNT_LOCKED），**不执行**凭证比对、不暴露密码对错（I-U7） |
| AU-02 | 锁定期内的 LOCKED 用户 + 错误密码 | 请求认证 | 拒绝（ACCOUNT_LOCKED），失败计数不变 |
| AU-03 | DISABLED 用户 + 正确密码 | 请求认证 | 拒绝（ACCOUNT_NOT_USABLE），凭证比对不执行 |
| AU-04 | 凭证过期（expiresAt 已过）+ 正确密码 | 请求认证 | 拒绝（CREDENTIALS_EXPIRED），账户状态不变（I-U8） |
| AU-05 | 用户不存在 | 请求认证 | 对外统一"认证失败"，审计记录 USER_NOT_FOUND（防枚举） |
| AU-06 | ACTIVE 用户 + 正确密码 | 请求认证 | 成功，产出 AuthenticatedPrincipal（含 AuthMethod），发布 UserAuthenticated，计数清零 |
| AU-07 | 寁码错误一次后正确 | 请求认证 | 成功，计数清零（I-U4） |
| AU-08 | 密码策略实现替换（CredentialHasher 伪实现注入） | 认证 | 结果一致（策略可替换，hasher 不渗透领域逻辑） |

### 认证记录（AuthenticationRecord）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| AR-01 | 任意认证结果 | 追加记录 | 不可修改/删除，含 Username/Result/OccurredAt |

### 角色聚合（Role）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| RO-01 | 合法输入 | 创建角色 | 发布 RoleCreated |
| RO-02 | 已含权限 P1 的角色 | 再次绑定 P1 | 幂等拒绝/无变化（I-R3） |
| RO-03 | 绑定未包含的权限 | 解绑 P2 | 抛出领域异常（I-R5） |
| RO-04 | SYSTEM 角色 | 尝试删除 | 抛出领域异常（I-R2） |
| RO-05 | CUSTOM 角色且存在授予记录 | 尝试删除 | 抛出领域异常（I-R4） |
| RO-06 | 任意角色 | 修改 RoleCode | 抛出领域异常（I-R1） |

### 机构聚合（Organization）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| OR-01 | 合法输入 | 创建子机构 | OrgPath 正确拼接父路径，发布 OrgCreated |
| OR-02 | 机构 A 及其后代 B | 把 A 移动到 B 之下 | 抛出领域异常（防环，I-O3） |
| OR-03 | 根机构 | 尝试删除/移动/停用 | 抛出领域异常（I-O2） |
| OR-04 | 存在 ACTIVE 子机构 | 停用/删除父机构 | 抛出领域异常（I-O4） |
| OR-05 | 合法移动 | A 移动到新父级 | 发布 OrgMoved，子孙路径级联重算 |

### 授权（RoleAssignment）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| AS-01 | 无角色用户 | 授予角色 R1 | RoleIds 含 R1，发布 RoleGranted |
| AS-02 | 已有 R1 | 再次授予 R1 | 幂等拒绝（I-A1） |
| AS-03 | 授予 DISABLED 角色 | 授予 | 抛出领域异常（I-A2） |
| AS-04 | 未授予 R2 | 撤销 R2 | 抛出领域异常（I-A3） |

### 鉴权（PermissionChecker，跨聚合集成）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| PC-01 | 用户持有含 `user:create` 权限的 ACTIVE 角色 | 鉴权 | 允许 |
| PC-02 | 用户仅持 DISABLED 角色 | 鉴权 | 拒绝 |
| PC-03 | 用户角色被解绑 | 鉴权 | 拒绝（缓存经 RoleRevoked 失效） |

### 跨上下文契约（事件契约测试）

| 规格 ID | 验证点 |
| --- | --- |
| CC-01 | UserDisabled 事件字段完整（UserId、OccurredAt、原因） |
| CC-02 | 访问控制消费 UserDisabled 后该用户鉴权一律拒绝（幂等重复消费不报错） |

## 3. 仓储集成测试要点

- `UsernameUniqueSpecification` / `RoleCodeUnique` / `OrgCodeUnique`：并发/重复插入被拒。
- `recentFailures(Username, since)`：仅统计窗口内失败数。

## 4. 实施顺序（红→绿→重构）

1. User 聚合 + 状态机 + 事件（US-01~11）
2. AuthenticationService 认证流程（AU-01~08，含预检顺序、凭证过期、防枚举）
3. Role / Permission 聚合（RO-01~06）
4. RoleAssignment（AS-01~04）
5. Organization（OR-01~05）
6. PermissionChecker（PC-01~03）+ 事件契约（CC-01~02）
