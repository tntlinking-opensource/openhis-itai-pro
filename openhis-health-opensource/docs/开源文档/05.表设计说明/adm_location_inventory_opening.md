# adm_location_inventory_opening

| 项 | 说明 |
|----|------|
| 表名 | `adm_location_inventory_opening` |
| 域 | 行政管理（ADM） |
| 说明 | 库房库存期初关闭态（独立表；仅药库/药房/科室药房） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 14 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `location_id` | `int8` | 否 |  | 位置主键（=adm_location.id，业务唯一） |
| `opening_closed` | `bool` | 否 | false | 是否已关闭期初 |
| `closed_time` | `timestamptz(6)` | 是 |  | 关闭时间 |
| `closed_by` | `int8` | 是 |  | 关闭操作人 |
| `tenant_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
