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
PasswordCredential { hash, salt, algorithm, updatedAt }   ← 整体替换，不局部修改
UserStatus = PENDING_ACTIVATION | ACTIVE | LOCKED | DISABLED
LockoutInfo  { failureCount, lockedUntil }                 ← 状态字段，转换生成新实例
RoleCode(2-50,唯一)  RoleType = SYSTEM | CUSTOM
PermissionCode = "资源:操作"（如 user:create）  Resource  Action
OrgCode  OrgName  OrgPath(物化路径 "/root/hq/dev/")
OrgType = GROUP | COMPANY | DEPARTMENT | VIRTUAL   OrgStatus = ACTIVE | DISABLED
```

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

### 3.2 AuthenticationRecord 聚合（身份上下文）

- 每次认证（无论成败）追加一条：`{ Username, UserId?, AuthResult(SUCCESS/FAILED/BLOCKED), OccurredAt, SourceIp }`
- 不可修改、不可删除（审计保留）。
- 事件：`UserAuthenticated`、`UserAuthenticationFailed`、`UserBlockedByLockout`。

### 3.3 Organization 聚合（组织上下文）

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

### 3.4 Role 聚合（访问控制上下文）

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

### 3.5 Permission 聚合（访问控制上下文）

- `PermissionCode = resource:action`，全局唯一，格式校验规约 `PermissionCodeFormatSpecification`。
- 事件：`PermissionRegistered`、`PermissionDisabled`。

### 3.6 RoleAssignment 聚合（访问控制上下文）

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
| `AuthenticationService` | 身份 | 编排：查用户→校验状态→校验凭证→记 LockoutInfo/发事件；凭证比对委托 `CredentialHasher`（接口） |
| `CredentialHasher` | 身份（接口，infra 实现） | 哈希与校验（BCrypt/Argon2） |
| `OrgTreeService` | 组织 | 移动机构的防环校验与 OrgPath 级联重算 |
| `PermissionChecker` | 访问控制 | 鉴权：UserId+PermissionCode → 允许/拒绝（聚合 ACTIVE 角色的权限集） |
| `PasswordComplexitySpecification` | 身份 | 密码复杂度判定（可组合规约） |
| `UsernameUniqueSpecification` / `RoleCodeUniqueSpecification` / `OrgCodeUniqueSpecification` | 各上下文 | 唯一性（仓储实现支撑） |
| `PermissionCodeFormatSpecification` | 访问控制 | `资源:操作` 格式判定 |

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
