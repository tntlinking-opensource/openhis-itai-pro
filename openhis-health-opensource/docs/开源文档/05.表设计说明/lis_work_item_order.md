# lis_work_item_order

| 项 | 说明 |
|----|------|
| 表名 | `lis_work_item_order` |
| 域 | 检验（LIS） |
| 说明 | 检验工单并管明细 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 是 |  |  |
| `org_id` | `int8` | 是 |  |  |
| `created_at` | `timestamp(6)` | 是 |  |  |
| `updated_at` | `timestamp(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamp(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `work_item_id` | `int8` | 否 |  |  |
| `service_request_id` | `int8` | 否 |  |  |
| `activity_id` | `int8` | 是 |  |  |
| `link_status_enum` | `varchar(32)` | 是 |  |  |
| `sort_number` | `int4` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
