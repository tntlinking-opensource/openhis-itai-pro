# zxplat_users

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_users` |
| 域 | 平台 |
| 说明 | 系统用户 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `user_name` | `VARCHAR(256)` | 否 |  | 登录用户名 |
| `email` | `VARCHAR(256)` | 是 |  | 邮箱 |
| `phone_number` | `VARCHAR(32)` | 是 |  | 手机号 |
| `password_hash` | `VARCHAR(256)` | 否 |  | 密码哈希 |
| `name` | `VARCHAR(64)` | 是 |  | 名 |
| `surname` | `VARCHAR(64)` | 是 |  | 姓 |
| `is_active` | `BOOLEAN` | 否 | true | 是否启用 |
| `is_locked_out` | `BOOLEAN` | 否 | false | 是否锁定 |
| `lockout_end` | `TIMESTAMP` | 是 |  | 锁定结束时间 |
| `access_failed_count` | `INTEGER` | 否 | 0 | 登录失败次数 |
| `extra_properties` | `JSONB` | 是 |  | 扩展属性 JSON |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | false | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `ukey_id` | `VARCHAR(128)` | 是 |  | UKey 标识 |
| `ukey_src_id` | `VARCHAR(128)` | 是 |  | UKey 来源标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
