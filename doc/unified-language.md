# 统一语言（Ubiquitous Language）— IAM 域

> 本术语表是跨产品、接口、测试、存储共用的**唯一语义标准**。实体属性、接口字段、存储注释语义必须同源本表。

## 1. 用户与会话

| 中文术语 | 英文术语 | 精确定义 | 备注 |
| --- | --- | --- | --- |
| 用户 | User | 系统中可被认证的主体；一个自然人对应一个用户 | 聚合根 |
| 用户标识 | UserId | 用户全局唯一标识（值对象） | 不可变 |
| 登录标识 | LoginIdentifier | username / email / mobile **任一**可作为登录凭证；三者各自全局唯一，至少其一非空 | username 不可变，email/mobile 可变更 |
| 用户名 | Username | 登录标识之一，全局唯一、创建后不可变、展示前脱敏 | 值对象 |
| 邮箱 / 手机号 | Email / Mobile | 登录标识之一，可空但填写时全局唯一；可变更（换绑） | 值对象 |
| 昵称 / 实名 | Nickname / RealNameVerified | 展示名（可改）；实名认证标记 | 值对象 |
| 账户状态 | UserStatus | `ACTIVE` 启用 / `LOCKED` 锁定 / `DISABLED` 停用；无注册激活环节，管理员创建即 ACTIVE | 枚举值对象 |
| 凭证 | Credential | 密码哈希+盐+算法+更新时间（+可选过期时间），**不可变值对象**，整体替换 | 哈希绝不外泄 |
| 凭证过期 | Credentials Expiry | 密码超出有效期：账户可用但认证被拒并强制改密；默认不启用 | 凭证维度，独立于 UserStatus |
| 认证 | Authentication | 三阶段流程：预检（账户状态）→ 凭证校验 → 后检（凭证过期） | 领域服务 |
| 认证主体 | AuthenticatedPrincipal | 认证成功产出的主体快照（UserId、Username、状态、认证方式、时间） | 值对象 |
| 认证方式 | AuthenticationMethod | `PASSWORD`（本期）/ `OAUTH2` / `SMS`（预留） | 策略 |
| 认证失败原因 | AuthFailureReason | ACCOUNT_NOT_USABLE / ACCOUNT_LOCKED / BAD_CREDENTIALS / CREDENTIALS_EXPIRED / USER_NOT_FOUND（仅审计，对外模糊） | 枚举 |
| 会话 | SessionState | 认证后的一次有效访问上下文（聚合根）：会话标识、用户标识、状态、权限版本快照 | 领域模型，实现框架无关 |
| 用户权限版本 | UserPermissionVersion | **每用户一份**的权威版本号（值对象），归属 RBAC 上下文；该用户授权变更（grant/revoke）时严格 +1，是会话重算的触发源 | 权威值，存于 RBAC 侧 |
| 权限版本（快照） | PermissionVersion | 会话聚合内保存的 `long` 快照值，来自对应 `UserPermissionVersion` 经 ACL 映射；与权威值不等即重算 | 会话字段，非权威 |
| 薄会话 | Thin Session | 对外令牌只携带会话标识与用户标识；权限一律由服务端会话态下发 | 不变量 |
| 会话失效 | Session Revocation | 用户停用/锁定/改密 → 该用户全部活跃会话立即失效 | 不变量 |
| 锁定 | Lockout | 连续认证失败达阈值后的临时禁入；到期自动解锁，管理员可提前解锁 | 策略可配置 |

## 2. 访问控制（RBAC）

| 中文术语 | 英文术语 | 定义 | 备注 |
| --- | --- | --- | --- |
| 角色 | Role | 权限的命名集合 + 数据范围规则的载体 | 聚合根 |
| 角色编码 | RoleKey | 全局唯一，创建后不可变 | 值对象 |
| 角色类型 | RoleType | `SYSTEM` 内置 / `CUSTOM` 自定义 | SYSTEM 禁删禁改标识；CUSTOM 必须配数据范围规则 |
| 权限 | Permission | 最小授权单元 `资源:操作`，类型 MENU / BUTTON / API | 聚合根 |
| 权限绑定 | PermissionBinding | 角色↔权限多对多，聚合内实体，去重；权限集合在聚合内维护 | 无独立关联表 CRUD |
| 菜单 | Menu | 界面导航节点：单父无环、**允许多个顶级节点**、路由/组件路径 | 聚合根 |
| 可见菜单 | Visible Menus | 用户可见菜单由所持角色权限并集**派生**，不存储角色-菜单关系 | 派生查询 |
| 授权 | RoleAssignment | 用户↔角色的授予记录聚合（去重、仅 ENABLED 角色、逐条审计），并持有该用户的 `UserPermissionVersion` 权威值 | 独立聚合 |
| 鉴权 | Permission Check | 权限并集判定；唯一真相在服务端会话态 | 领域服务 |
| 数据范围 | DataScope | 数据可见边界规则，随角色持有 | 值对象/规则 |
| 数据范围类型 | DataScopeType | `SELF` 仅本人（**默认**）/ `ORG` 本组织 / `ORG_AND_CHILD` 本组织及子组织 / `CUSTOM` 指定组织集合 | 无规则时按 SELF 收窄 |

## 3. 组织机构

| 中文术语 | 英文术语 | 定义 | 备注 |
| --- | --- | --- | --- |
| 机构 | Organization | 单父树形组织节点 | 聚合根 |
| 机构编码 | OrgCode | 全局唯一，创建后不可变 | 值对象 |
| 机构路径 | OrgPath | 物化路径，唯一索引，子树前缀匹配查询 | 值对象 |
| 机构类型 | OrgType | `GROUP` / `COMPANY` / `DEPARTMENT` / `VIRTUAL` | 枚举值对象 |
| 组织状态 | OrgStatus | `ENABLED` / `DISABLED`，**可逆**（停用后可重新启用） | 值对象 |
| 有效状态 | EffectiveOrgStatus | 本节点状态 ∧ 全部祖先链状态的**运行时派生只读值**：不落库、不发事件、不参与流转 | 派生 |
| 根机构 | Root Organization | 组织树唯一根，不可移动、不可停用 | 不变量 |
| 主归属 | Primary Affiliation | 用户在机构树中的主部门归属（唯一） | 跨上下文标识引用 |
| 兼职归属 | Concurrent Affiliation | 主归属之外的附加归属 | 列表，支持 |
| 组织删除 | — | **不支持**：组织只有停用，无删除操作 | 决断 |

## 4. 跨上下文通用

| 中文术语 | 英文术语 | 定义 |
| --- | --- | --- |
| 聚合根 | Aggregate Root | 一致性边界的入口对象 |
| 不变量 | Invariant | 聚合边界内任何状态下必须成立的业务规则 |
| 领域事件 | Domain Event | 聚合内发生的、对其他上下文有业务意义的事实 |
| 规约 | Specification | 可组合的业务判定 |
| 防腐层 | Anticorruption Layer (ACL) | 上下文间转换外部模型的隔离层 |
| 幂等写 | Idempotent Write | 值未变即幂等：不改状态、不发事件、不递增版本；前置校验仍执行 |

## 5. 命名约束

- 接口 DTO 字段、数据库列、测试方法名一律采用本表英文术语（驼峰/下划线风格随技术栈）。
- **禁止**同义异名：不得出现 `account/user` 并存（账户语义并入用户）、`group/org` 并存（统一 Organization）、`permit/privilege`（统一 Permission）、`menu/permission` 混用（菜单是权限的展现派生）。
- 状态枚举值与本表英文一致，禁止自造同义状态。
