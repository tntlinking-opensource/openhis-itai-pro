# pacs_integration_log

| 项 | 说明 |
|----|------|
| 表名 | `pacs_integration_log` |
| 域 | 影像（PACS） |
| 说明 | PACS 集成接口日志 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `direction_enum` | `varchar(16)` | 否 |  |  |
| `action_code` | `varchar(64)` | 否 |  |  |
| `entity_type` | `varchar(64)` | 是 |  |  |
| `entity_id` | `int8` | 是 |  |  |
| `outcome_enum` | `varchar(16)` | 否 |  |  |
| `request_body` | `text` | 是 |  |  |
| `response_body` | `text` | 是 |  |  |
| `error_message` | `varchar(512)` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
