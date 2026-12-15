# 领域模型详述 — 用户 / 角色 / 机构 / 认证

## 1. 聚合总览

| 上下文 | 聚合根 | 聚合内成员 | 一致性边界（不变量） |
| --- | --- | --- | --- |
| 身份 | `User` | 值对象：Username、Email、Phone、PasswordCredential、UserProfile、LockoutInfo | 状态机合法流转；凭证哈希不可变；锁定计数单调递增直至解锁 |
| 身份 | `AuthenticationRecord` | 值对象：Username、AuthResult、OccurredAt、SourceIp | 一次认证一条记录（仅追加） |
| 组织 | `Organization` | 值对象：OrgCode、OrgName、OrgPath、OrgType、ParentOrgId | 编码唯一；树不成环；根机构不可删/移 |
| 访问控制 | `Role` | 实体：PermissionBinding（PermissionId、GrantedAt） | 编码唯一；SYSTEM 角色不可删；绑定去重 |
| 访问控制 | `Permission` | 值对象：PermissionCode、Resource、Action、Status | 编码唯一且 `资源:操作` 格式 |
| 访问控制 | `RoleAssignment` | 值对象：UserId、RoleIds 集合、每项 GrantedAt | 角色去重；仅允许引用 ACTIVE 角色 |

## 2. 值对象（全部不可变）

```
UserId(UUIDv7)  Username(3-50字符,全局唯一)  Email  Phone
PasswordCredential { hash, salt, algorithm, updatedAt, expiresAt? }  ← 整体替换，不局部修改
UserStatus = PENDING_ACTIVATION | ACTIVE | LOCKED | DISABLED
LockoutInfo  { failureCount, lockedUntil }                 ← 状态字段，转换生成新实例
AuthFailureReason = ACCOUNT_NOT_USABLE | ACCOUNT_LOCKED | BAD_CREDENTIALS
                  | CREDENTIALS_EXPIRED | USER_NOT_FOUND(仅内部审计，对外模糊)
AuthMethod = PASSWORD | OAUTH2 | SMS                      ← 本期仅 PASSWORD
AuthenticatedPrincipal { UserId, Username, UserStatus, AuthMethod, authenticatedAt }
RoleCode(2-50,唯一)  RoleType = SYSTEM | CUSTOM
PermissionCode = "资源:操作"（如 user:create）  Resource  Action
OrgCode  OrgName  OrgPath(物化路径 "/root/hq/dev/")
OrgType = GROUP | COMPANY | DEPARTMENT | VIRTUAL   OrgStatus = ACTIVE | DISABLED
```

> 与 Spring Security `UserDetails` 的四个账户维度对齐：`enabled`↔UserStatus(DISABLED)、`locked`↔UserStatus(LOCKED)、`accountNonExpired`↔UserStatus(PENDING_ACTIVATION 语义近似)、`credentialsNonExpired`↔PasswordCredential.expiresAt。凭证过期**独立于账户状态**建模。

## 3. 聚合与领域事件

### 3.1 User 聚合（身份上下文）

```
User
 ├─ UserId id
 ├─ Username username（不可变）
 ├─ PasswordCredential credential（不可变，变更=替换）
 ├─ UserProfile profile { 姓名, 邮箱, 手机 }(整体替换)
 ├─ UserStatus status
 ├─ OrgId? primaryOrgId   ← 跨上下文标识引用，仅存 ID
 ├─ List<OrgId> concurrentOrgIds
 └─ LockoutInfo lockout
```

**领域事件**：`UserRegistered` → `UserActivated` → `UserPasswordChanged` → `UserLocked` / `UserUnlocked` → `UserDisabled` / `UserEnabled` → `UserPrimaryOrgChanged`（发给组织侧审计）

**状态机（不变量 I-U1~I-U6）**：

```
注册 ──→ PENDING_ACTIVATION ──激活──→ ACTIVE
 ACTIVE ──连续失败达阈值──→ LOCKED ──到期/解锁──→ ACTIVE
 ACTIVE ──管理员停用──→ DISABLED ──启用──→ ACTIVE
（非法迁移一律拒绝，如 PENDING_ACTIVATION ─✗─→ LOCKED）
```

| 编号 | 不变量 |
| --- | --- |
| I-U1 | Username 创建后不可变；全局唯一（仓储规约 `UsernameUniqueSpecification`） |
| I-U2 | 密码必须满足 `PasswordComplexitySpecification`（长度≥8 + 字符类别≥3，参数可配置） |
| I-U3 | 仅 `ACTIVE` / `LOCKED(未到期)` 状态之外可认证；即 `PENDING_ACTIVATION`、`DISABLED`、锁定期内 `LOCKED` 一律拒绝认证 |
| I-U4 | 锁定计数在成功认证后清零；达到阈值(默认5)后置 `lockedUntil = now + 锁定时长(默认30min)` |
| I-U5 | 凭证替换必须发布 `UserPasswordChanged`，且新凭证满足 I-U2 |
| I-U6 | 状态流转必须符合状态机；非法流转抛出领域异常 |
| I-U7 | 认证预检顺序固定：先账户状态（I-U3）后凭证比对；锁定/停用用户**不暴露**凭证对错信息（防信息泄露） |
| I-U8 | 凭证过期（PasswordCredential.expiresAt 已过）拒绝认证并返回 `CREDENTIALS_EXPIRED`，账户状态不受影响；改密后恢复 |

### 3.2 认证流程建模（参考 Spring Security DaoAuthenticationProvider 语义）

认证编排在身份上下文内完成，流程显式分阶段，账户状态检查**先于**凭证比对（对应 Spring Security 的 pre/post authentication checks）：

```
AuthenticationService.authenticate(AuthMethod, 认证材料)
 │
 1. 加载用户（UserRepository.ofUsername）
 │    └─ 不存在 → 返回模糊失败（防用户枚举），审计记录 USER_NOT_FOUND
 2. 预检 preAuthCheck（账户状态，聚合内不变量 I-U3）
 │    ├─ PENDING_ACTIVATION / DISABLED → ACCOUNT_NOT_USABLE
 │    └─ LOCKED 未到期 → ACCOUNT_LOCKED
 3. 凭证校验（CredentialHasher.matches，策略接口）
 │    └─ 失败 → 记 LockoutInfo 失败计数（I-U4），BAD_CREDENTIALS
 4. 后检 postAuthCheck（凭证维度）
 │    └─ PasswordCredential.expiresAt 已过期 → CREDENTIALS_EXPIRED（强制改密）
 5. 成功 → 清零计数、发布 UserAuthenticated、产出 AuthenticatedPrincipal
```

**认证方式策略（AuthenticationMethod 策略接口，对应 AuthenticationProvider 家族）**：

| 策略 | 本期 | 说明 |
| --- | --- | --- |
| `PasswordAuthenticationMethod` | ✅ | 账号+密码哈希校验 |
| `OAuth2AuthenticationMethod` | 预留 | 外部 IdP，届时凭证模型扩展 |
| `SmsAuthenticationMethod` | 预留 | 一次性验证码 |

策略只负责"凭证校验"（第 3 步）；预检/后检/锁定计数是**所有策略共享的通用流程**，编排在 AuthenticationService 内——即 Spring Security 中 ProviderManager + DaoAuthenticationProvider 通用逻辑的领域化。

**领域异常体系（对应 AuthenticationException 家族）**：

| 领域异常 | 对应 Spring Security 异常 | 触发 |
| --- | --- | --- |
| `AccountNotUsableException` | DisabledException / AccountExpiredException | PENDING_ACTIVATION / DISABLED |
| `AccountLockedException` | LockedException | 锁定期内 |
| `BadCredentialsException` | BadCredentialsException | 凭证不匹配 |
| `CredentialsExpiredException` | CredentialsExpiredException | 密码过期 |

> 对外（接口层/登录响应）统一模糊为"认证失败"，具体原因仅进 AuthenticationRecord 审计，防枚举与信息泄露。

### 3.3 AuthenticationRecord 聚合（身份上下文）

- 每次认证（无论成败）追加一条：`{ Username, UserId?, AuthMethod, AuthFailureReason?, AuthResult(SUCCESS/FAILED), OccurredAt, SourceIp }`
- 不可修改、不可删除（审计保留）。
- 事件：`UserAuthenticated`、`UserAuthenticationFailed`、`UserBlockedByLockout`。

### 3.4 Organization 聚合（组织上下文）

```
Organization
 ├─ OrgId id
 ├─ OrgCode code（不可变）
 ├─ OrgName name
 ├─ OrgType type
 ├─ OrgStatus status
 ├─ OrgId? parentOrgId（根机构为空）
 └─ OrgPath path（物化路径）
```

**事件**：`OrgCreated`、`OrgRenamed`、`OrgMoved`、`OrgDisabled`、`OrgEnabled`、`OrgDeleted`

| 编号 | 不变量 |
| --- | --- |
| I-O1 | OrgCode 全局唯一 |
| I-O2 | 根机构（系统预置）不可删除、不可移动、不可停用 |
| I-O3 | 移动机构时，新父节点不能是自己或自己的后代（防环）；移动后 `OrgPath` 由领域服务重算（子孙机构路径级联重算，跨聚合，经领域服务+事件完成） |
| I-O4 | 删除/停用机构前必须无 `ACTIVE` 状态子机构（默认禁止级联，待澄清确认） |
| I-O5 | `OrgPath` 必须与 `parentOrgId` 链一致（由领域服务保证，构造校验） |

### 3.5 Role 聚合（访问控制上下文）

```
Role
 ├─ RoleId id
 ├─ RoleCode code（不可变）
 ├─ RoleName name
 ├─ RoleType type = SYSTEM | CUSTOM
 ├─ RoleStatus status
 └─ List<PermissionBinding>   ← 聚合内实体
      └─ { PermissionId, GrantedAt }
```

**事件**：`RoleCreated`、`RolePermissionGranted`、`RolePermissionRevoked`、`RoleDisabled`、`RoleEnabled`、`RoleDeleted`

| 编号 | 不变量 |
| --- | --- |
| I-R1 | RoleCode 全局唯一、创建后不可变 |
| I-R2 | `SYSTEM` 类型角色不可删除、不可修改 RoleCode |
| I-R3 | 同一权限在同一角色内至多绑定一次（绑定去重，重复绑定幂等拒绝或忽略，测试驱动确定） |
| I-R4 | 删除 `CUSTOM` 角色前必须已无用户授予记录（默认禁止级联，待澄清确认） |
| I-R5 | 解绑不存在的权限绑定 → 领域异常 |

### 3.6 Permission 聚合（访问控制上下文）

- `PermissionCode = resource:action`，全局唯一，格式校验规约 `PermissionCodeFormatSpecification`。
- 事件：`PermissionRegistered`、`PermissionDisabled`。

### 3.7 RoleAssignment 聚合（访问控制上下文）

```
RoleAssignment
 ├─ UserId userId（聚合自然键，跨上下文标识引用）
 └─ List<RoleGranted> { RoleId, GrantedAt, GrantedBy }
```

| 编号 | 不变量 |
| --- | --- |
| I-A1 | RoleId 集合去重（重复授予幂等拒绝） |
| I-A2 | 仅允许授予 `ACTIVE` 状态角色（校验依赖角色查询，经应用服务编排，聚合校验状态输入） |
| I-A3 | 撤销未授予的角色 → 领域异常 |
| I-A4 | 授予/撤销必须发布 `RoleGranted` / `RoleRevoked` 事件（审计与缓存失效） |

> 设计取舍：授权关系独立成聚合而非塞进 User 或 Role，避免用户聚合跨上下文膨胀，且授予记录的并发修改不锁用户聚合。

## 4. 领域服务与规约

| 名称 | 上下文 | 职责 |
| --- | --- | --- |
| `AuthenticationService` | 身份 | 编排（对应 ProviderManager 语义）：加载用户→预检→委托策略校验凭证→后检→计数/发事件；自身不含具体凭证比对逻辑 |
| `AuthenticationMethod`（策略接口） | 身份 | 各认证方式的凭证校验（对应 AuthenticationProvider 家族）；本期实现 `PasswordAuthenticationMethod` |
| `CredentialHasher` | 身份（接口，infra 实现） | 哈希与校验（对应 PasswordEncoder：BCrypt/Argon2） |
| `OrgTreeService` | 组织 | 移动机构的防环校验与 OrgPath 级联重算 |
| `PermissionChecker` | 访问控制 | 鉴权：UserId+PermissionCode → 允许/拒绝（聚合 ACTIVE 角色的权限集） |
| `PasswordComplexitySpecification` | 身份 | 密码复杂度判定（可组合规约） |
| `UsernameUniqueSpecification` / `RoleCodeUniqueSpecification` / `OrgCodeUniqueSpecification` | 各上下文 | 唯一性（仓储实现支撑） |
| `PermissionCodeFormatSpecification` | 访问控制 | `资源:操作` 格式判定 |

### 4.1 Spring Security 集成边界（防腐层映射）

| Spring Security 概念 | 本领域模型 | 归属层 |
| --- | --- | --- |
| `AuthenticationManager` / `ProviderManager` | `AuthenticationService` 编排 | domain |
| `AuthenticationProvider` 家族 | `AuthenticationMethod` 策略 | domain 接口 / infra 实现 |
| `UserDetailsService` | `UserRepository.ofUsername` + ACL 适配 | interfaces 适配器 |
| `UserDetails` | `User` 聚合 / `UserSnapshot` | domain |
| `PasswordEncoder` | `CredentialHasher` | domain 接口 / infra 实现 |
| `Authentication`（结果） | `AuthenticatedPrincipal` + `AuthenticationRecord` | domain |
| `GrantedAuthority` | `RoleCode`/`PermissionCode` 经 ACL 转换 | 防腐层（登录/鉴权时装配） |
| `SecurityContext` / `SecurityContextHolder` / Session | 不进领域模型 | interfaces（Spring Security 托管） |
| `AuthenticationException` 家族 | 领域异常（§3.2 表） | domain（接口层由 ACL 转译为 HTTP 语义） |
| `DaoAuthenticationProvider` pre/post checks | 认证三阶段流程（§3.2） | domain（编排于 AuthenticationService） |

> 原则：领域层不 import Spring Security；`GrantedAuthority` 的装配（ROLE_ 前缀、authority 字符串化）发生在接口层防腐适配器中，字段语义以统一语言为准。会话/记住我/CSRF 等框架能力由 Spring Security 原生提供，**不自建**（符合硬性约束第 3 条）。

## 5. 仓储接口（domain 层定义，infrastructure 实现）

- `UserRepository`：`ofId(UserId)`、`ofUsername(Username)`、`add(User)`、`update(User)`
- `AuthenticationRecordRepository`：`append(record)`、`recentFailures(Username, since)`
- `OrganizationRepository`：`ofId`、`children(OrgId)`、`ofCode`、`subtree(OrgPath)`
- `RoleRepository`：`ofId`、`ofCode`、`activeRolesOfIds(...)`
- `PermissionRepository`：`ofId`、`ofCode`
- `RoleAssignmentRepository`：`ofUserId(UserId)`、`save(RoleAssignment)`

## 6. 边界模糊点（需业务澄清，默认值先行）

| # | 问题 | 默认方案 |
| --- | --- | --- |
| Q1 | 用户是否可多机构兼职 | 主归属唯一 + 支持兼职列表 |
| Q2 | 删除被授予中的角色 | 禁止删除，须先解绑（I-R4） |
| Q3 | 删除有子机构/用户的机构 | 禁止删除（I-O4），用户迁移另行处理 |
| Q4 | 锁定策略参数 | 5 次失败 / 30 分钟，配置化 |
| Q5 | 超级管理员建模 | 内置 SYSTEM 角色 `SUPER_ADMIN`，绑定全部权限，不可删 |
| Q6 | 本期认证方式 | 仅账号密码；认证方式抽象为策略接口预留 OAuth2/短信 |

## 7. 风险与取舍说明

1. **RoleAssignment 独立聚合**是本项目最重要的边界决策：换来授权并发独立与用户聚合纯净，代价是多一次聚合加载；测试将覆盖授予/撤销/去重/状态过滤四类行为。
2. **用户状态机与认证规则集中在 User 聚合**（I-U3/I-U4），而非写在应用服务——认证服务只编排不判定。
3. **菜单（Menu）暂不建模**：权限点与菜单解耦，菜单作为权限的展现映射放后续"界面导航"模块，避免本模型膨胀。
4. OrgPath 级联重算跨多个 Organization 聚合，属跨聚合一致性行为，用领域服务 + `OrgMoved` 事件在应用层完成，聚合内只保证自身路径合法（I-O5）。
