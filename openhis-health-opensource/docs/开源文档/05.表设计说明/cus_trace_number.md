# cus_trace_number

| 项 | 说明 |
|----|------|
| 表名 | `cus_trace_number` |
| 域 | 自定义（CUS） |
| 说明 | 追溯码主档（DM-CUS-010） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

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
| `version` | `int4` | 否 | 0 |  |
| `trace_no` | `varchar(255)` | 否 |  | 单码；租户内业务唯一 |
| `item_table` | `varchar(255)` | 否 |  | 品项物理表名（本期仅 med_medication_definition） |
| `item_id` | `int8` | 否 |  | 药品定义标识 |
| `lot_number` | `varchar(255)` | 否 |  | 批号 |
| `trace_unit_code` | `varchar(64)` | 否 |  | 追溯码所贴包装单位（建码快照；发退换算优先 ratio） |
| `trace_unit_ratio` | `numeric(18, 6)` | 是 |  | 建码时 1 个追溯码单位对应的拆零数量快照；发退优先本列 |
| `remaining_split_quantity` | `numeric(18, 4)` | 否 | 0 | 拆零剩余量（最小单位） |
| `in_hospital_status_enum` | `varchar(32)` | 否 |  | IN_HOSPITAL / NOT_IN_HOSPITAL |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
