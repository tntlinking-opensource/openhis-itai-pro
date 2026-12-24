# med_medication_dispense

| 项 | 说明 |
|----|------|
| 表名 | `med_medication_dispense` |
| 域 | 药品（MED） |
| 说明 | 药品 medication dispense |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 45 |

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
| `bus_no` | `varchar(255)` | 否 |  | 药品发放聚合根 |
| `status_enum` | `varchar(255)` | 否 |  | status 枚举值 |
| `not_performed_reason_enum` | `varchar(255)` | 是 |  | notPerformedReason 枚举值 |
| `status_changed_time` | `timestamptz(6)` | 是 |  | statusChanged 时间 |
| `dispense_enum` | `varchar(255)` | 否 |  | dispense 枚举值 |
| `medication_id` | `int8` | 否 |  | medication 标识 |
| `patient_id` | `int8` | 否 |  | patient 标识 |
| `encounter_id` | `int8` | 否 |  | encounter 标识 |
| `location_id` | `int8` | 否 |  | location 标识 |
| `med_req_id` | `int8` | 否 |  | medReq 标识 |
| `quantity` | `numeric(18,2)` | 否 |  | 数量 |
| `unit_code` | `varchar(255)` | 否 |  | unit 代码 |
| `dispense_quantity` | `numeric(18,2)` | 是 |  | 发药数量 |
| `lot_number` | `varchar(255)` | 是 |  | 批号 |
| `trace_no` | `varchar(50000)` | 是 |  | trace 编号 |
| `preparer_id` | `int8` | 是 |  | preparer 标识 |
| `prepare_time` | `timestamptz(6)` | 是 |  | prepare 时间 |
| `practitioner_id` | `int8` | 是 |  | practitioner 标识 |
| `dispense_time` | `timestamptz(6)` | 是 |  | dispense 时间 |
| `limit_time` | `timestamptz(6)` | 是 |  | limit 时间 |
| `planned_dispense_time` | `timestamptz(6)` | 是 |  | plannedDispense 时间 |
| `procedure_id` | `int8` | 是 |  | procedure 标识 |
| `summary_no` | `varchar(255)` | 是 |  | summary 编号 |
| `des_location_id` | `int8` | 是 |  | desLocation 标识 |
| `rec_practitioner_id` | `int8` | 是 |  | recPractitioner 标识 |
| `dosage_instruction` | `varchar(255)` | 是 |  | 用法说明 |
| `method_code` | `varchar(255)` | 是 |  | method 代码 |
| `frequency_code` | `varchar(255)` | 是 |  | frequency 代码 |
| `dose` | `numeric(18,6)` | 是 |  | 剂量 |
| `dose_unit_code` | `varchar(255)` | 是 |  | doseUnit 代码 |
| `max_unit` | `numeric(18,2)` | 是 |  | max单元 |
| `support_info` | `varchar(255)` | 是 |  | 辅助信息 |
| `part_type_code` | `varchar(255)` | 是 |  | partType 代码 |
| `dispense_frequency_code` | `varchar(255)` | 是 |  | dispenseFrequency 代码 |
| `cashier_settlement_id` | `int8` | 是 |  | 交账批次标识（含待审）；空=未交账 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
