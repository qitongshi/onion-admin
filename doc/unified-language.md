# 统一语言（Ubiquitous Language）— IAM 域

> 本术语表是跨产品、接口、测试、存储共用的**唯一语义标准**。实体属性、接口字段、存储注释语义必须同源本表。

## 1. 身份与认证

| 中文术语 | 英文术语 | 精确定义 | 备注 |
| --- | --- | --- | --- |
| 用户 | User | 系统中可被认证的主体，包含账户、凭证与档案信息 | 聚合根 |
| 用户标识 | UserId | 用户全局唯一标识（值对象） | 不可变 |
| 用户名 | Username | 用户登录名，全局唯一，创建后**不可变** | 值对象 |
| 账户状态 | UserStatus | 用户生命周期状态：`PENDING_ACTIVATION` 待激活 / `ACTIVE` 启用 / `LOCKED` 锁定 / `DISABLED` 停用 | 枚举值对象 |
| 凭证 | Credential | 用于证明用户身份的秘密材料（密码哈希+盐等），值对象，**不可变**，变更即整体替换 | 不存明文 |
| 密码 | Password | 凭证的一种，仅以哈希形态存在于领域内 | 复杂度受规约约束 |
| 认证 | Authentication | 用凭证换取"已认证主体"的过程，分**预检（账户状态）→ 凭证校验 → 后检（凭证过期）**三阶段 | 领域服务 |
| 认证主体 | AuthenticatedPrincipal | 认证成功产出的主体快照（UserId、Username、UserStatus、认证方式） | 值对象，不可变 |
| 认证方式 | AuthenticationMethod | 认证策略：`PASSWORD` 账号密码（本期）/ `OAUTH2` / `SMS`（预留） | 枚举+策略接口 |
| 凭证过期 | Credentials Expiry | 密码超出有效期：账户可用但认证被拒并强制改密，区别于账户状态 | 凭证维度，独立于 UserStatus |
| 认证失败原因 | AuthFailureReason | `ACCOUNT_NOT_USABLE` / `ACCOUNT_LOCKED` / `BAD_CREDENTIALS` / `CREDENTIALS_EXPIRED` / `USER_NOT_FOUND`（对外模糊化） | 枚举值对象 |
| 会话 | Session | 认证成功后颁发的一次有效访问上下文（令牌） | Spring Security 接口层托管，不进领域 |
| 锁定 | Lockout | 连续认证失败达到阈值后的临时禁入状态，到期或管理员解锁后恢复 | 策略可配置 |
| 激活 | Activation | 待激活用户转为启用状态的动作 | 发布事件 |

## 2. 访问控制（RBAC）

| 中文术语 | 英文术语 | 定义 | 备注 |
| --- | --- | --- | --- |
| 角色 | Role | 权限的命名集合，授权的载体 | 聚合根 |
| 角色编码 | RoleCode | 角色全局唯一编码，创建后**不可变** | 值对象 |
| 角色类型 | RoleType | `SYSTEM` 系统内置 / `CUSTOM` 自定义 | SYSTEM 角色不可删除 |
| 权限 | Permission | 对某资源的某操作的最小授权单元（权限点），如 `user:create` | 聚合根 |
| 权限编码 | PermissionCode | `资源:操作` 格式的全局唯一编码 | 值对象 |
| 权限绑定 | PermissionBinding | 角色↔权限的多对多关系，聚合内实体 | 去重 |
| 授权 | Authorization(Grant) | 将角色授予用户的动作与结果 | 跨上下文 |
| 授予记录 | RoleAssignment | 用户↔角色的绑定关系（一个用户的全部角色授予） | 访问控制上下文聚合 |
| 鉴权 | Permission Check | 判定"某用户是否拥有某权限"的查询 | 领域服务/规约 |
| 停用角色 | Disable Role | 角色进入不生效状态；已授予用户的绑定保留，鉴权时跳过 | 可逆 |

## 3. 组织机构

| 中文术语 | 英文术语 | 定义 | 备注 |
| --- | --- | --- | --- |
| 机构 | Organization | 树形组织节点：集团/公司/部门的统一建模 | 聚合根 |
| 机构编码 | OrgCode | 全局唯一，创建后**不可变** | 值对象 |
| 机构路径 | OrgPath | 物化路径，如 `/root/hq/dev/`，用于祖先/后代查询 | 值对象，随移动重算 |
| 机构类型 | OrgType | `GROUP` 集团 / `COMPANY` 公司 / `DEPARTMENT` 部门 / `VIRTUAL` 虚拟组织 | 枚举值对象 |
| 机构状态 | OrgStatus | `ACTIVE` 启用 / `DISABLED` 停用 | 值对象 |
| 根机构 | Root Organization | 系统预置的树根，**不可删除、不可移动** | 不变量 |
| 主归属 | Primary Affiliation | 用户在机构树中的主部门归属（唯一） | 跨上下文引用 |
| 兼职归属 | Concurrent Affiliation | 用户在主归属之外的附加归属 | 默认支持，需澄清确认 |

## 4. 跨上下文通用

| 中文术语 | 英文术语 | 定义 |
| --- | --- | --- |
| 聚合根 | Aggregate Root | 一致性边界的入口对象 |
| 不变量 | Invariant | 聚合边界内任何状态下必须成立的业务规则 |
| 领域事件 | Domain Event | 聚合内发生的、对其他上下文有业务意义的事实 |
| 规约 | Specification | 可组合的业务判定（如密码复杂度） |
| 防腐层 | Anticorruption Layer (ACL) | 上下文间转换外部模型的隔离层 |

## 5. 命名约束

- 接口 DTO 字段、数据库列、测试方法名一律采用本表英文术语（驼峰/下划线风格随技术栈）。
- **禁止**同义异名：如不得同时出现 `account/user`（账户≠用户）、`group/org`（统一用 Organization）、`permit/privilege`（统一用 Permission）。
- 状态枚举值与本表英文一致，禁止自造同义状态。
