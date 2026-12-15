# 限界上下文划分与上下文映射（文本版）— IAM 域

## 1. 子域划分与投入优先级

| 子域 | 类型 | 说明 | 优先级 |
| --- | --- | --- | --- |
| 权限与 RBAC（角色、权限、菜单、数据范围） | **核心域** | 本系统作为通用后台的产品差异化能力：权限并集判定、数据范围、撤销零延迟 | P0 |
| 用户与会话 | 支撑域 | 凭证、账号、状态、会话、登录用例 | P0 |
| 组织 | 支撑域 | 单父树形组织、有效停用，为数据范围提供锚点 | P1 |
| 字典/日志/文件/基础配置 | 通用域 | 后续模块，可采购/复用方案 | P2 |

## 2. 限界上下文与代码落点

```
┌───────────────────────────────────────────────────────────────┐
│                        通用后台管理系统（单仓多模块）              │
│                                                               │
│  ┌──────────────┐  ┌────────────────┐  ┌───────────────────┐  │
│  │ 组织上下文     │  │ 用户与会话上下文 │  │ 权限与 RBAC 上下文 │  │
│  │ org-service   │  │ auth-service   │  │ permission-svc   │  │
│  │               │  │                │  │                   │  │
│  │ Organization  │  │ User           │  │ Role             │  │
│  │ (机构聚合)     │  │ SessionState   │  │ Permission       │  │
│  │ OrgPath       │  │ Authentication │  │ Menu             │  │
│  │ EffectiveOrg  │  │ Record(审计)   │  │ RoleAssignment   │  │
│  │ Status(派生)  │  │                │  │ DataScopeRule    │  │
│  └──────────────┘  └────────────────┘  └───────────────────┘  │
│                                                               │
│           common-domain（公共基座：聚合根/值对象/规约/          │
│           事件接口/仓储接口/错误映射，无框架依赖）               │
└───────────────────────────────────────────────────────────────┘
```

### 2.1 组织上下文（org-service）

- **职责**：机构树建立、移动、启停；OrgPath 重算；effectiveStatus 派生解析。
- **对外能力**：`OrgInfo` 查询（OHS）：按 OrgId 返回机构快照（含路径与有效状态），供数据范围展开与挂用户校验。

### 2.2 用户与会话上下文（auth-service）

- **职责**：用户凭证、账号状态、锁定、会话生命周期与级联失效、认证流程。
- **对外能力**：`AuthenticationService`（OHS）认证；`UserSnapshot` 事件流（UserCreated/Disabled/Enabled/Locked/Moved 等）。
- **明确不做什么**：不判断用户有什么权限、不管角色。

### 2.3 权限与 RBAC 上下文（permission-service）

- **职责**：角色与权限定义、绑定、授权记录、菜单树、数据范围规则、鉴权判定。
- **对外能力**：`PermissionChecker`（OHS）；`RoleGranted`/`RoleRevoked` 事件携带该用户 `UserPermissionVersion` 新值，驱动**该用户**会话态重算。
- **明确不做什么**：不校验凭证、不管账号状态。

## 3. 上下文映射关系

| 关系 | 上游 → 下游 | 集成模式 | 说明 |
| --- | --- | --- | --- |
| 组织 → 用户与会话 | Organization → Identity | 客户-供应商 + ACL | 用户聚合仅持 `OrgId` 标识引用；挂用户时经 ACL 校验目标组织 effectiveStatus（有效停用分支禁挂） |
| 用户与会话 → 权限 | Identity → Access Control | OHS + 事件流 + ACL | 授权变更（RoleGranted/RoleRevoked）→ 会话权限版本重算；停用/锁定用户 → 会话级联失效后鉴权一律拒绝 |
| 组织 → 权限 | Organization → Access Control | OHS + ACL | 数据范围 ORG_AND_CHILD/CUSTOM 按组织路径展开；组织移动（OrgTreeChanged）触发数据范围快照失效 |
| 权限 → 用户与会话 | Access Control → Identity | 事件流 + ACL | `RoleGranted`/`RoleRevoked` 携带该用户新版本号，由 RBAC 侧发起；会话态仅**该用户**消费重算（每用户版本，范围隔离）；`GrantedAuthority` 装配发生在防腐层 |
| 三上下文 → 审计 | — | 事件订阅 | 领域事件落地审计（后续通用域） |

## 4. 跨上下文契约要点

1. **跨上下文引用一律用标识（OrgId / UserId / RoleId / PermissionId / SessionId），禁止对象级引用**。
2. 事件以**已发生事实**命名（过去式），消费方幂等；值未变即幂等：不改状态、不发事件、不递增版本。
3. 密码哈希绝不出现在值对象、DTO、日志、事件中；事件载荷只带 UserId 等标识。
4. 鉴权链路：认证（用户与会话）→ 会话态（权限版本）→ 鉴权（RBAC 并集判定）。
5. 单仓多模块（Maven 多模块），模块间依赖单向：`permission-service`、`auth-service`、`org-service` 均可依赖 `common-domain`，业务模块之间只经事件/OHS/ACL 交互。
