# wkf_device_dispense

| 项 | 说明 |
|----|------|
| 表名 | `wkf_device_dispense` |
| 域 | 工作流与供应（WKF） |
| 说明 | 工作流 device dispense |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 39 |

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
| `bus_no` | `varchar(255)` | 否 |  | 业务编号 |
| `device_req_id` | `int8` | 否 |  | 设备req标识 |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举值 |
| `based_on_table` | `varchar(255)` | 是 |  | 依据表名 |
| `based_on_id` | `int8` | 是 |  | basedon标识 |
| `not_performed_reason_enum` | `varchar(255)` | 是 |  | notperformed原因枚举值 |
| `dispense_category_enum` | `varchar(255)` | 是 |  | 发药category枚举值 |
| `quantity` | `numeric(18,2)` | 否 |  | 数量 |
| `unit_code` | `varchar(255)` | 否 |  | 单元编码 |
| `lot_number` | `varchar(255)` | 是 |  | 批号 |
| `device_def_id` | `int8` | 否 |  | 设备def标识 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `performer_id` | `int8` | 是 |  | performer标识 |
| `location_id` | `int8` | 是 |  | 位置/科室标识 |
| `part_type_code` | `varchar(255)` | 是 |  | part类型编码 |
| `dispense_quantity` | `numeric(18,2)` | 是 |  | 发药数量 |
| `preparer_id` | `int8` | 是 |  | preparer标识 |
| `prepare_time` | `timestamptz(6)` | 是 |  | prepare时间 |
| `dispense_time` | `timestamptz(6)` | 是 |  | 发药时间 |
| `limit_time` | `timestamptz(6)` | 是 |  | limit时间 |
| `planned_dispense_time` | `timestamptz(6)` | 是 |  | planned发药时间 |
| `des_location_id` | `varchar(255)` | 是 |  | des位置标识 |
| `rec_practitioner_id` | `varchar(255)` | 是 |  | rec医护人员标识 |
| `support_info` | `varchar(255)` | 是 |  | 辅助信息 |
| `usage_instruction` | `varchar(255)` | 是 |  | 用法说明 |
| `dispense_frequency_code` | `varchar(255)` | 是 |  | 发药频次编码 |
| `trace_no` | `varchar(50000)` | 是 |  | 追踪编号 |
| `procedure_id` | `int8` | 是 |  | 处置标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
