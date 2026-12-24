# zxplat_settings

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_settings` |
| 域 | 平台 |
| 说明 | 系统设置 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 14 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `name` | `VARCHAR(256)` | 否 |  | 设置键 |
| `value` | `TEXT` | 是 |  | 设置值 |
| `provider_name` | `VARCHAR(64)` | 是 |  | 提供者类型 |
| `provider_key` | `VARCHAR(256)` | 是 |  | 提供者键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `description` | `VARCHAR(512)` | 是 |  | 描述 |
| `created_at` | `TIMESTAMP` | 否 | CURRENT_TIMESTAMP | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
