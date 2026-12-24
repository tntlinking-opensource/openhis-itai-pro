# cus_trace_number_record

| 项 | 说明 |
|----|------|
| 表名 | `cus_trace_number_record` |
| 域 | 自定义（CUS） |
| 说明 | 追溯码记录 TraceNumberRecord（只 INSERT，DM-CUS-010） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 23 |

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
| `trace_number_id` | `int8` | 否 |  |  |
| `trace_no` | `varchar(255)` | 否 |  |  |
| `record_category_enum` | `varchar(32)` | 否 |  | HOSPITAL_IO / INTERNAL_TRANSFER |
| `record_direction_enum` | `varchar(16)` | 否 |  | IN / OUT |
| `location_type_enum` | `varchar(64)` | 是 |  |  |
| `location_id` | `int8` | 是 |  |  |
| `location_store_id` | `int8` | 是 |  |  |
| `lot_number` | `varchar(255)` | 否 |  |  |
| `quantity` | `numeric(18, 4)` | 否 |  |  |
| `unit_code` | `varchar(64)` | 否 |  |  |
| `split_quantity` | `numeric(18, 4)` | 是 |  | 本条记录拆零量（写侧换算后落库，库位轧差直读） |
| `operation_type` | `varchar(64)` | 否 |  |  |
| `bus_no` | `varchar(255)` | 是 |  |  |

## 备注

数据库外键：

- `trace_number_id` → `cus_trace_number.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
