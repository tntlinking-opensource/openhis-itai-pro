# msfx_upload_attempt

| 项 | 说明 |
|----|------|
| 表名 | `msfx_upload_attempt` |
| 域 | 码上放心 |
| 说明 | — |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |
| `record_id` | `BIGINT` | 否 |  |  |
| `attempt_type_enum` | `VARCHAR(32)` | 否 |  |  |
| `success_flag` | `BOOLEAN` | 否 |  |  |
| `request_summary` | `VARCHAR(1000)` | 是 |  |  |
| `response_summary` | `VARCHAR(2000)` | 是 |  |  |
| `msg_code` | `VARCHAR(64)` | 是 |  |  |
| `msg_info` | `VARCHAR(1000)` | 是 |  |  |
| `duration_ms` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `created_at` | `TIMESTAMP` | 否 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
