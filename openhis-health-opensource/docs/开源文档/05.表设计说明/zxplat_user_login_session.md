# zxplat_user_login_session

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_user_login_session` |
| 域 | 平台 |
| 说明 | 用户登录后的服务端会话：租户 / 医院 / 科室选择（跨重启持久化） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 5 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `user_id` | `BIGINT` | 否 |  | 用户标识 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `hospital_organization_id` | `BIGINT` | 是 |  | hospital机构标识 |
| `organization_unit_id` | `BIGINT` | 是 |  | 机构单元标识 |
| `updated_at` | `TIMESTAMP` | 否 | CURRENT_TIMESTAMP | 最后更新时间 |

## 备注

数据库外键：

- `user_id` → `zxplat_users.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
