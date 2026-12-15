# 测试策略概览 — 用户 / 会话 / 组织 / 角色 / 权限 / 菜单

> TDD 之"红"：先写失败的测试，再实现转绿。测试命名与断言语义同源统一语言。

## 1. 分层策略

| 层 | 覆盖目标 | 占比 |
| --- | --- | --- |
| 领域层单元测试 | 聚合不变量、状态机、领域事件发布、幂等、规约 | ~70% |
| 仓储/应用集成测试 | 唯一性约束、跨聚合编排、事件消费、权限版本重算 | ~25% |
| 验收测试（少量） | 登录、授权、会话失效端到端用例 | ~5% |

## 2. 行为规格清单（Given-When-Then，先红后绿）

### 用户聚合（User）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| US-01 | 合法输入（含至少一个登录标识） | 管理员创建用户 | 状态 ACTIVE，发布 UserCreated（载荷只有标识） |
| US-02 | 仅填 username 无 email/mobile | 创建 | 成立（至少其一非空即合法） |
| US-03 | 已占用 email 的用户 | 创建/换绑同 email | 唯一性规约拒绝（I-U1） |
| US-04 | 任意状态用户 | 尝试修改 Username | 抛领域异常（不可变） |
| US-05 | ACTIVE 用户 | 换绑 mobile（未被占用） | 成功，哈希与密码无关不受影响 |
| US-06 | 弱密码 | 变更凭证 | 抛领域异常（I-U2） |
| US-07 | 锁定计数=阈值-1 且再次登录失败 | 记录失败 | 置 LOCKED，lockedUntil=now+30min，发布 UserLocked（I-U4） |
| US-08 | 任意用户 | 停用 | 状态 DISABLED，发布 UserDisabled |
| US-09 | DISABLED 用户 | 启用 | 状态 ACTIVE，发布 UserEnabled（可逆） |
| US-10 | 非法状态迁移（如 DISABLED→LOCKED） | 尝试流转 | 抛领域异常（I-U6） |
| US-11 | 任意事件发布 | 检查载荷 | 不含密码哈希（I-U7） |

### 会话聚合（SessionState）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| SS-01 | 认证成功 | 开会话 | 令牌只含 SessionId+UserId，权限在服务端会话态（I-S1 薄会话） |
| SS-02 | 用户有 2 个活跃会话 | 用户被停用 | 全部会话 REVOKED（I-S2 级联失效） |
| SS-03 | 用户改密 | 变更凭证 | 其他活跃会话 REVOKED（I-U5 + I-S2） |
| SS-04 | 用户被锁定 | 锁定 | 活跃会话 REVOKED |
| SS-05 | 会话 ACTIVE 且权限版本=5 | 授权变更递增版本→6 | 会话复核触发 PermissionsRecalculated（I-S3 撤销零延迟） |
| SS-06 | 会话过期时间已过 | 复核 | 会话 EXPIRED，拒绝请求 |

### 认证流程（AuthenticationService）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| AU-01 | 锁定期内 LOCKED 用户+正确密码 | 登录 | 拒绝 ACCOUNT_LOCKED，不执行凭证比对（预检先于比对） |
| AU-02 | 锁定期内 LOCKED 用户+错误密码 | 登录 | 拒绝 ACCOUNT_LOCKED，失败计数不变 |
| AU-03 | DISABLED 用户+正确密码 | 登录 | 拒绝 ACCOUNT_NOT_USABLE |
| AU-04 | 启用密码有效期且已过期+正确密码 | 登录 | 拒绝 CREDENTIALS_EXPIRED，账户状态不变（I-U8） |
| AU-05 | 登录标识不存在 | 登录 | 对外统一"认证失败"，审计记 USER_NOT_FOUND（防枚举） |
| AU-06 | ACTIVE 用户 + 正确密码（三凭证任一） | 登录 | 成功，产出 AuthenticatedPrincipal，开 SessionState |
| AU-07 | 密码错误后正确 | 登录 | 成功，计数清零 |
| AU-08 | 替换 CredentialHasher 伪实现 | 登录 | 结果一致（策略可替换） |
| AU-09 | username / email / mobile 三种标识 | 分别登录 | 同一用户，均可成功（三凭证口径） |

### 认证记录（AuthenticationRecord）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| AR-01 | 任意认证结果 | 追加记录 | 不可修改/删除，含 LoginIdentifier/Result/OccurredAt/SourceIp |

### 角色聚合（Role）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| RO-01 | 合法输入 | 创建角色 | 发布 RoleCreated |
| RO-02 | 已含权限 P1 | 再次绑定 P1 | 幂等：无事件、无版本递增（I-R5） |
| RO-03 | SYSTEM 角色 | 尝试删除 | 抛领域异常（I-R2） |
| RO-04 | 任意角色 | 修改 RoleKey | 抛领域异常（I-R1） |
| RO-05 | CUSTOM 角色 | 不配数据范围规则 | 抛领域异常（I-R4） |
| RO-06 | 角色停用 | 停用 | 可逆，发布 RoleDisabled；权限绑定保留 |

### 权限与菜单（Permission / Menu）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| PM-01 | 权限编码 "user"（无冒号操作） | 注册权限 | 格式规约拒绝 |
| PM-02 | 菜单 A 及其后代 B | 把 A 移到 B 下 | 抛领域异常（防环） |
| PM-03 | 多个顶级菜单（parentId 空） | 建树 | 合法（允许多顶级） |
| PM-04 | 菜单无权限标识且可见 | 派生可见菜单 | 对全员可见（I-M2） |

### 组织聚合（Organization）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| OR-01 | 合法输入 | 创建子机构 | OrgPath=父路径拼接，发布 OrgCreated |
| OR-02 | 机构 A 及其后代 B | A 移到 B 之下 | 抛领域异常（防环，I-O3） |
| OR-03 | 根机构 | 尝试移动/停用 | 抛领域异常（I-O2） |
| OR-04 | 任意机构 | 尝试删除 | 不存在该操作（I-O5 只停用） |
| OR-05 | 祖先链含 DISABLED 节点的子节点 | 查询 effectiveStatus | 派生为停用；不落库不发事件（I-O6） |
| OR-06 | 有效停用分支 | 挂新子组织/挂新用户 | 拒绝（I-O6） |
| OR-07 | 停用机构 | 启用 | 恢复 ENABLED（可逆），发布 OrgEnabled |
| OR-08 | 合法移动 | A 移到新父级 | 单事务完成子树路径重算，发布 OrgTreeChanged |

### 授权（RoleAssignment）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| AS-01 | 无角色用户 | 授予角色 R1 | RoleGranted 列表含 R1，发布 RoleGranted，权限版本递增 |
| AS-02 | 已有 R1 | 再次授予 R1 | 幂等：无事件、无版本递增（I-A1） |
| AS-03 | DISABLED 角色 | 授予 | 抛领域异常（I-A2） |
| AS-04 | 未授予 R2 | 撤销 R2 | 抛领域异常（I-A3） |
| AS-05 | 授予后撤销 | 撤销 | 发布 RoleRevoked，权限版本递增 |

### 鉴权与数据范围（PermissionChecker / DataScopeResolver）

| 规格 ID | Given | When | Then |
| --- | --- | --- | --- |
| PC-01 | 用户持含 `user:create` 权限的 ENABLED 角色 | 鉴权 | 允许（权限并集） |
| PC-02 | 用户仅持 DISABLED 角色 | 鉴权 | 拒绝 |
| PC-03 | 角色被撤销 | 会话复核 | 权限版本重算后拒绝（零延迟） |
| DS-01 | 角色无数据范围规则 | 解析 | 按 SELF 收窄，不得返回本组织数据（I-R4） |
| DS-02 | ORG_AND_CHILD 角色归属 /hq/dev/ | 解析 | 范围=/hq/dev/ 前缀展开子树 |
| DS-03 | CUSTOM 指定 org1（org1 有子 org2） | 解析 | 仅 org1 精确匹配，不展开 org2 |
| DS-04 | 组织移动 | OrgTreeChanged | 数据范围快照失效并重算 |

### 跨上下文契约（事件契约测试）

| 规格 ID | 验证点 |
| --- | --- |
| CC-01 | UserDisabled 事件字段完整（UserId、OccurredAt），不含敏感信息 |
| CC-02 | RBAC 消费 UserDisabled 后该用户鉴权一律拒绝；重复消费幂等不报错 |
| CC-03 | RoleGranted/RoleRevoked → 权限版本递增 → SessionState 重算链路完整 |

## 3. 仓储集成测试要点

- LoginIdentifier 三字段唯一性（username/email/mobile）：重复插入被拒。
- `activeSessionsOf(UserId)` 级联撤销的事务一致性。
- `findSubtreeByPath` 前缀匹配与移动后路径正确性。
- 权限版本并发递增（乐观锁/原子递增）。

## 4. 实施顺序（红→绿→重构）

1. User 聚合 + 状态机 + 三凭证 + 事件（US-01~11）
2. SessionState + 级联失效 + 权限版本（SS-01~06）
3. AuthenticationService 三阶段流程（AU-01~09）
4. Role / Permission 聚合 + 幂等（RO-01~06、PM-01）
5. RoleAssignment + 权限版本递增（AS-01~05）
6. Organization + effectiveStatus（OR-01~08）
7. Menu + 鉴权 + 数据范围（PM-02~04、PC-01~03、DS-01~04）
8. 事件契约（CC-01~03）
