# 领域模型详述 — 用户 / 会话 / 组织 / 角色 / 权限 / 菜单

> 本版吸收交接文档语义并经决断（SessionState 进领域、RoleAssignment 独立聚合、三凭证登录、无激活流程、组织停用可逆+派生有效状态、只停用不删除、Menu 聚合入 RBAC、数据范围四类默认 SELF、幂等口径统一、单仓多模块）。

## 1. 聚合总览

| 上下文 | 聚合根 | 聚合内成员 | 一致性边界（不变量） |
| --- | --- | --- | --- |
| 用户与会话 | `User` | 值对象：Username、Email、Mobile、Nickname、RealNameVerified、PasswordCredential、LockoutInfo | 三凭证唯一；状态机；锁定计数；哈希不外泄 |
| 用户与会话 | `SessionState` | 值对象：SessionStatus、PermissionVersion、时间戳 | 薄会话；级联失效；版本重算 |
| 用户与会话 | `AuthenticationRecord` | 值对象：LoginIdentifier、AuthResult、AuthFailureReason | 仅追加，不可修改删除 |
| 组织 | `Organization` | 值对象：OrgCode、OrgName、OrgPath、OrgType、ParentOrgId、OrgStatus | 编码唯一；树不成环；根不可移动停用；无删除 |
| 权限 RBAC | `Role` | 实体：PermissionBinding；值对象：DataScopeRule | 编码唯一；内置禁删；绑定去重；CUSTOM 必配数据范围 |
| 权限 RBAC | `Permission` | 值对象：PermissionCode、PermissionType | 编码唯一、`资源:操作` 格式 |
| 权限 RBAC | `Menu` | 值对象：RoutePath、ComponentPath、Visible、PermissionCode? | 单父无环；多顶级；结构调整不改鉴权口径 |
| 权限 RBAC | `RoleAssignment` | 值对象：UserId、RoleGranted 列表 | 去重；仅 ENABLED 角色；逐条审计 |

## 2. 值对象（全部不可变）

```
UserId(UUIDv7)
LoginIdentifier = Username(3-50,唯一,不可变,脱敏展示) | Email(唯一,可变更) | Mobile(唯一,可变更)
                   └─ 三者至少其一非空；任一可作登录凭证
PasswordCredential { hash, salt, algorithm, updatedAt, expiresAt? }  ← 整体替换；expiresAt 默认空(不启用密码有效期)
UserStatus = ACTIVE | LOCKED | DISABLED        ← 无 PENDING_ACTIVATION（管理员创建即 ACTIVE）
LockoutInfo { failureCount, lockedUntil }
AuthFailureReason = ACCOUNT_NOT_USABLE | ACCOUNT_LOCKED | BAD_CREDENTIALS
                  | CREDENTIALS_EXPIRED | USER_NOT_FOUND(仅审计,对外模糊)
AuthMethod = PASSWORD | OAUTH2 | SMS           ← 本期仅 PASSWORD
AuthenticatedPrincipal { UserId, Username, UserStatus, AuthMethod, authenticatedAt }
SessionStatus = ACTIVE | REVOKED | EXPIRED
RoleKey(2-50,唯一,不可变)   RoleType = SYSTEM | CUSTOM
PermissionCode = "资源:操作"   PermissionType = MENU | BUTTON | API
DataScopeType = SELF(默认) | ORG | ORG_AND_CHILD | CUSTOM
OrgCode  OrgName  OrgPath(物化路径)   OrgType = GROUP | COMPANY | DEPARTMENT | VIRTUAL
OrgStatus = ENABLED | DISABLED(可逆)
EffectiveOrgStatus = 本节点 ∧ 祖先链（运行时派生只读，不落库不发事件）
```

## 3. 聚合与领域事件

### 3.1 User 聚合（用户与会话上下文）

```
User
 ├─ UserId id
 ├─ Username username（不可变，脱敏展示）
 ├─ Email? email / Mobile? mobile（登录标识，可变更，填写即唯一，至少其一非空）
 ├─ Nickname nickname / RealNameVerified realNameVerified
 ├─ PasswordCredential credential（不可变，变更=整体替换+事件）
 ├─ UserStatus status
 ├─ OrgId? primaryOrgId + List<OrgId> concurrentOrgIds  ← 跨上下文标识引用
 └─ LockoutInfo lockout
```

**领域事件**：`UserCreated`（默认角色授予由 RBAC 侧订阅）、`UserDisabled` / `UserEnabled`、`UserLocked` / `UserUnlocked`、`PasswordChanged`（强制其他会话下线）、`UserMoved`（数据范围快照失效）、`LoginSucceeded` / `LoginFailed`（风控统计）。

> 事件载荷**只带标识**：密码哈希绝不出现在值对象、DTO、日志、事件中。

**状态机**：

```
管理员创建 ──→ ACTIVE
 ACTIVE ──连续失败达阈值──→ LOCKED ──到期自动解锁/管理员解锁──→ ACTIVE
 ACTIVE ──停用──→ DISABLED ──启用──→ ACTIVE（可逆）
```

| 编号 | 不变量 |
| --- | --- |
| I-U1 | username / email / mobile 各自全局唯一；至少其一非空（登录标识口径） |
| I-U2 | 密码满足 `PasswordComplexitySpecification`（长度≥8 + 字符类别≥3，可配置） |
| I-U3 | 仅 ACTIVE 且非锁定期可登录；DISABLED、锁定期内一律拒绝（预检先于凭证比对，不暴露凭证对错） |
| I-U4 | 锁定计数成功登录后清零；达阈值（默认5次）置 lockedUntil=now+锁定时长（默认30min） |
| I-U5 | 凭证替换必须发布 PasswordChanged 且满足 I-U2；改密强制其他会话下线 |
| I-U6 | 状态流转符合状态机；非法迁移抛领域异常 |
| I-U7 | 密码哈希不外泄（事件/DTO/日志仅含标识） |
| I-U8 | 凭证过期（expiresAt 已过，可选启用）拒绝登录并要求改密，账户状态不受影响 |

### 3.2 SessionState 聚合（用户与会话上下文）

```
SessionState
 ├─ SessionId id
 ├─ UserId userId
 ├─ SessionStatus status = ACTIVE | REVOKED | EXPIRED
 ├─ long permissionVersion                ← 权限版本快照（来自 UserPermissionVersion，经 ACL 映射）
 ├─ issuedAt / expiresAt / lastSeenAt?
 └─ revoke() / expire() / recalculate(newVersion)
```

**领域事件**：`SessionStarted`、`SessionRevoked`、`SessionExpired`、`PermissionsRecalculated`（权限版本变更时发布）。

| 编号 | 不变量 |
| --- | --- |
| I-S1 | 薄会话：对外令牌只含 SessionId + UserId；权限一律由服务端会话态下发，令牌不含权限 |
| I-S2 | 级联失效：用户 DISABLED / LOCKED / PasswordChanged → 该用户全部 ACTIVE 会话立即 REVOKED |
| I-S3 | 每请求服务端复核会话态与权限版本；该用户授权变更递增其 `UserPermissionVersion`，会话快照落后则重算 → 撤销零延迟，不等待令牌过期；**改 A 用户不影响 B 用户会话** |

> 实现框架无关：会话的物理载体（Spring Session / Redis / 自研）是基础设施映射，不反向影响本聚合。

### 3.3 认证流程建模

```
AuthenticationService.authenticate(AuthMethod, 登录标识+材料)
 1. 加载用户（三凭证任一查询）
     └─ 不存在 → 模糊失败（防枚举），审计记 USER_NOT_FOUND
 2. 预检（账户状态，I-U3）
     ├─ DISABLED → ACCOUNT_NOT_USABLE
     └─ LOCKED 锁定期内 → ACCOUNT_LOCKED
 3. 凭证校验（AuthenticationMethod 策略，本期 PasswordAuthenticationMethod；哈希经 CredentialHasher）
     └─ 失败 → 记 LockoutInfo（I-U4），BAD_CREDENTIALS
 4. 后检（凭证维度）
     └─ expiresAt 已过 → CREDENTIALS_EXPIRED（改密后恢复）
 5. 成功 → 清零计数、开 SessionState、发布 LoginSucceeded、产出 AuthenticatedPrincipal
```

领域异常体系（对应 Spring Security AuthenticationException 家族，接口层 ACL 转译 HTTP 语义）：`AccountNotUsableException`、`AccountLockedException`、`BadCredentialsException`、`CredentialsExpiredException`。

### 3.4 AuthenticationRecord 聚合（用户与会话上下文）

- 每次认证（无论成败）仅追加：`{ LoginIdentifier, UserId?, AuthMethod, AuthFailureReason?, AuthResult, OccurredAt, SourceIp }`；不可修改删除。
- 事件：`LoginSucceeded`、`LoginFailed`（风控统计消费）。

### 3.5 Organization 聚合（组织上下文）

```
Organization
 ├─ OrgId id
 ├─ OrgCode code（不可变）
 ├─ OrgName name / OrgType type
 ├─ OrgStatus status = ENABLED | DISABLED（可逆）
 ├─ OrgId? parentOrgId（根机构为空）
 └─ OrgPath path（物化路径，唯一索引）
```

**领域事件**：`OrgCreated`、`OrgRenamed`、`OrgMoved`、`OrgDisabled`、`OrgEnabled`、`OrgTreeChanged`（子树级联，驱动数据范围快照失效与前端树刷新）。

| 编号 | 不变量 |
| --- | --- |
| I-O1 | OrgCode 全局唯一 |
| I-O2 | 组织树唯一根；根机构不可移动、不可停用；禁止把某节点移成新根 |
| I-O3 | 单父无环：新父节点不能是自己或后代；移动 = 改父 + 子树路径重算（领域服务，单事务） |
| I-O4 | OrgPath 路径段与祖先链逐一对应，否则按数据损坏拒绝 |
| I-O5 | **无删除**：组织只有停用；停用可逆 |
| I-O6 | **effectiveStatus 派生**（本节点 ∧ 祖先链）：不落库、不发事件、不写子树；有效停用分支 → 禁挂新子组织、禁挂新用户、前端灰显；**不影响登录、数据范围展开与会话复核** |

### 3.6 Role 聚合（权限 RBAC 上下文）

```
Role
 ├─ RoleId id / RoleKey key（不可变） / RoleName
 ├─ RoleType type = SYSTEM | CUSTOM
 ├─ RoleStatus status = ENABLED | DISABLED
 ├─ List<PermissionBinding>（聚合内实体）{ PermissionId, GrantedAt }
 └─ DataScopeRule { DataScopeType type; List<OrgId> customOrgs? }
```

**领域事件**：`RoleCreated`、`RolePermissionAssigned` / `RolePermissionRevoked`、`RoleDisabled` / `RoleEnabled`、`DataScopeChanged`。

| 编号 | 不变量 |
| --- | --- |
| I-R1 | RoleKey 全局唯一、创建后不可变 |
| I-R2 | SYSTEM 角色禁删、禁改标识；内置 SUPER_ADMIN 不可删 |
| I-R3 | 权限集合在聚合内维护（无独立关联表 CRUD）；绑定去重 |
| I-R4 | CUSTOM 角色必须配置数据范围规则；默认（无规则时）按 SELF 收窄，不得返回本组织数据 |
| I-R5 | 幂等：值未变的绑定/解绑 → 不改状态、不发事件、不递增权限版本；前置校验仍执行 |

### 3.7 Permission 聚合（权限 RBAC 上下文）

- `PermissionCode = 资源:操作`，全局唯一，`PermissionCodeFormatSpecification` 校验；类型 MENU / BUTTON / API。
- 事件：`PermissionCreated`、`PermissionDisabled`。

### 3.8 Menu 聚合（权限 RBAC 上下文）

```
Menu
 ├─ MenuId id / MenuId? parentId（空=顶级，允许多个顶级节点）
 ├─ MenuName / RoutePath / ComponentPath
 ├─ Visible visible
 └─ PermissionCode? requiredPermission（空且可见 → 全员可见）
```

| 编号 | 不变量 |
| --- | --- |
| I-M1 | 单父无环；结构调整（移动菜单）不改变鉴权口径 |
| I-M2 | 角色可见菜单由权限并集**派生**（无角色-菜单存储）；无权限标识且可见的菜单对全员可见 |
- 事件：`MenuTreeChanged`（前端菜单刷新）。

### 3.9 RoleAssignment 聚合（权限 RBAC 上下文）

```
RoleAssignment
 ├─ UserId userId（聚合自然键，跨上下文标识引用）
 ├─ UserPermissionVersion version（权威值，初始 1）
 └─ List<RoleGranted> { RoleId, GrantedAt, GrantedBy }
```

| 编号 | 不变量 |
| --- | --- |
| I-A1 | RoleId 去重；重复授予幂等（不改状态不发事件不递增版本） |
| I-A2 | 仅允许授予 ENABLED 状态角色 |
| I-A3 | 撤销未授予的角色 → 领域异常 |
| I-A4 | 授予/撤销发布 `RoleGranted` / `RoleRevoked`（携带新版本号）并**递增该用户的 `UserPermissionVersion`** → 仅该用户会话态重算（撤销零延迟） |
| I-A5 | 版本与授权变更在同一聚合内原子递增；幂等变更不递增；版本号严格单调递增 |

> 决断记录：
> 1. 授权关系独立成聚合而非收进 User（避免大而全与并发互锁）；不变量归属决定聚合边界。
> 2. 权限版本取**每用户一份**（非全局）：版本号语义为「该用户权限第几版」，改 A 用户不影响 B 用户会话，重算范围精确、无全局并发热点。权威值存于 RBAC 侧 `RoleAssignment`，会话侧仅持 `long` 快照经 ACL 映射。

## 4. 领域服务与规约

| 名称 | 上下文 | 职责 |
| --- | --- | --- |
| `AuthenticationService` | 用户与会话 | 三阶段编排（加载→预检→策略校验→后检→计数/开 Session/发事件）；不含具体凭证比对 |
| `AuthenticationMethod`（策略接口） | 用户与会话 | 各认证方式凭证校验；本期 `PasswordAuthenticationMethod` |
| `CredentialHasher` | 用户与会话（接口） | 哈希与校验（BCrypt/Argon2，infra 实现） |
| `SessionService` | 用户与会话 | 会话开立/复核/级联失效/权限版本重算 |
| `OrgTreeService` | 组织 | 防环校验、子树路径重算、effectiveStatus 解析器 |
| `PermissionChecker` | 权限 RBAC | 权限并集判定（从会话态取权限快照；未命中时聚合加载） |
| `DataScopeResolver` | 权限 RBAC | 数据范围展开：ORG/ORG_AND_CHILD 按 OrgPath、CUSTOM 精确匹配不展开子树；SELF 仅本人 |
| `PasswordComplexitySpecification` / 唯一性规约 / `PermissionCodeFormatSpecification` | 各上下文 | 可组合规约 |

### 4.1 Spring Security 集成边界（防腐层映射，实现期生效）

| Spring Security 概念 | 本领域模型 | 归属层 |
| --- | --- | --- |
| `AuthenticationManager` / `ProviderManager` | `AuthenticationService` | domain |
| `AuthenticationProvider` 家族 | `AuthenticationMethod` 策略 | domain 接口 / infra |
| `UserDetailsService` | 三凭证加载 + ACL 适配 | interfaces |
| `UserDetails` 四账户维度 | `UserStatus` + `PasswordCredential.expiresAt` | domain |
| `PasswordEncoder` | `CredentialHasher` | domain 接口 / infra |
| `SecurityContext` / Session | `SessionState`（聚合）→ Spring Session 载体 | domain + infra |
| `GrantedAuthority` | RoleKey/PermissionCode 经 ACL 装配 | 防腐层 |
| 会话/记住我/CSRF | Spring Security 原生能力，不自建 | interfaces |

> 领域层不 import Spring Security；框架服务于领域边界，不反向定义模型。

## 5. 仓储接口（domain 层定义，infrastructure 实现）

- `UserRepository`：`ofId`、`ofLoginIdentifier(LoginIdentifier)`、`add`、`update`
- `SessionRepository`：`ofId`、`activeSessionsOf(UserId)`、`add`、`update`、`revokeAll(UserId)`
- `AuthenticationRecordRepository`：`append`、`recentFailures(LoginIdentifier, since)`
- `OrganizationRepository`：`findById`、`findTree`、`findSubtreeByPath`、`ofCode`
- `RoleRepository`：`ofId`、`ofKey`、`enabledRolesOfIds(...)`
- `PermissionRepository`：`ofId`、`ofCode`
- `RoleAssignmentRepository`：`ofUserId`、`save`
- `MenuRepository`：`findTree`、`ofId`

## 6. 代码落点（单仓多模块）

```
backend/
├── common-domain/          公共基座：聚合根、值对象、实体标识、领域事件接口、
│                           规约接口、仓储接口、不可变调用上下文、统一错误映射（无框架依赖）
├── auth-service/           用户与会话：User / SessionState / AuthenticationRecord 聚合、
│                           认证流程、会话装配、登录用例
├── permission-service/     权限与 RBAC：Role / Permission / Menu / RoleAssignment、
│                           数据范围规则、鉴权
└── org-service/           组织：Organization 聚合、OrgPath、树规约、有效状态解析器
```

每个业务模块内四层：`domain` → `application`（用例编排，不写业务规则）→ `infrastructure` → `interfaces`。

## 7. 风险与取舍说明

1. **RoleAssignment 独立聚合**（决断）：避免 User 大而全与档案/授权并发互锁；代价是查询多一次聚合加载，由应用服务编排。
2. **SessionState 进领域**（决断）：会话与撤销零延迟是业务规则（停用用户→会话立即失效）而非技术细节；物理载体后置到基础设施。
3. **组织只停用不删除 + effectiveStatus 派生**（决断）：历史数据安全优先；派生不落库避免子树状态同步爆炸。
4. **可见菜单派生而非存储**：消灭角色-菜单关联表，菜单树调整与鉴权解耦。
5. 数据范围默认 SELF：宁可收窄不可越权；CUSTOM 精确匹配不展开子树，防止权限蔓延。
6. 幂等口径统一（值未变→无副作用）：所有写操作共享，测试断言覆盖。
