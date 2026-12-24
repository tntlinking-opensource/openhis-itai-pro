# cus_encounter_history

| 项 | 说明 |
|----|------|
| 表名 | `cus_encounter_history` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 encounter history |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `name` | `varchar(255)` | 否 |  | 就诊历史里程碑聚合根 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `request_id` | `int8` | 是 |  | 请求标识（如 ServiceRequest） |
| `request_table_name` | `varchar(255)` | 是 |  | 请求表名（与 requestId 成对出现） |
| `original_organization_id` | `int8` | 是 |  | 原科室标识 |
| `target_organization_id` | `int8` | 是 |  | 目标科室标识 |
| `original_location_id` | `int8` | 是 |  | 原位置标识（病区/床位等） |
| `target_location_id` | `int8` | 是 |  | 目标位置标识（病区/床位等） |
| `out_way_code` | `varchar(255)` | 是 |  | 出院方式编码（仅离院类里程碑使用） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
