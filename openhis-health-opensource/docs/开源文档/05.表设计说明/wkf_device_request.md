# wkf_device_request

| 项 | 说明 |
|----|------|
| 表名 | `wkf_device_request` |
| 域 | 工作流与供应（WKF） |
| 说明 | 工作流 device request |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 58 |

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
| `bus_no` | `varchar(255)` | 是 |  | 业务编号 |
| `prescription_no` | `varchar(255)` | 是 |  | 处方编号 |
| `activity_id` | `int8` | 是 |  | 活动标识 |
| `package_id` | `int8` | 是 |  | package标识 |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举值 |
| `intent_code` | `varchar(255)` | 是 |  | intent编码 |
| `category_enum` | `varchar(255)` | 是 |  | category枚举值 |
| `priority_enum` | `varchar(255)` | 是 |  | priority枚举值 |
| `perform_flag` | `bool` | 是 |  | perform标志位 |
| `group_no` | `varchar(255)` | 是 |  | 分组编号 |
| `device_type_code` | `varchar(255)` | 是 |  | 设备类型编码 |
| `quantity` | `numeric(18,2)` | 否 |  | 数量 |
| `unit_code` | `varchar(255)` | 是 |  | 单元编码 |
| `lot_number` | `varchar(255)` | 是 |  | 批号 |
| `device_def_id` | `int8` | 否 |  | 设备def标识 |
| `device_specifications` | `varchar(255)` | 是 |  | 设备specifications |
| `requester_id` | `int8` | 是 |  | requester标识 |
| `org_id` | `int8` | 是 |  | 机构标识 |
| `location_id` | `int8` | 是 |  | 位置/科室标识 |
| `perform_location` | `int8` | 是 |  | perform位置 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `rate_code` | `varchar(255)` | 是 |  | rate编码 |
| `use_time` | `timestamptz(6)` | 是 |  | use时间 |
| `use_start_time` | `timestamptz(6)` | 是 |  | use开始时间 |
| `use_end_time` | `timestamptz(6)` | 是 |  | use结束时间 |
| `use_timing` | `varchar(255)` | 是 |  | 用药时机 |
| `req_opened_time` | `timestamptz(6)` | 是 |  | 开立时间（首次建草稿） |
| `req_authored_time` | `timestamptz(6)` | 是 |  | 签发时间 |
| `stop_time` | `timestamptz(6)` | 是 |  | 停嘱时间 |
| `stopper_id` | `int8` | 是 |  | 停嘱人（医务人员主键） |
| `performer_enum` | `varchar(255)` | 是 |  | performer枚举值 |
| `performer_id` | `int8` | 是 |  | performer标识 |
| `perform_org_id` | `int8` | 是 |  | performorg标识 |
| `as_need_flag` | `bool` | 是 |  | asneed标志位 |
| `as_need_reason` | `varchar(255)` | 是 |  | asneed原因 |
| `contract_code` | `varchar(255)` | 是 |  | 合同编码 |
| `refund_device_id` | `int8` | 是 |  | refund设备标识 |
| `yb_class_enum` | `varchar(255)` | 是 |  | 医保class枚举值 |
| `trace_no` | `varchar(50000)` | 是 |  | 追踪编号 |
| `encounter_diagnosis_ids` | `varchar(2000)` | 是 |  | 绑定就诊诊断主键 CSV（有序，首位为主诊断 adm_encounter_diagnosis.id） |
| `observation_id_json` | `varchar(255)` | 是 |  | 观察项ID JSON |
| `support_info` | `varchar(255)` | 是 |  | 辅助信息 |
| `based_on_table` | `varchar(255)` | 是 |  | 依据表名 |
| `based_on_id` | `int8` | 是 |  | basedon标识 |
| `generate_source_enum` | `varchar(255)` | 是 |  | generate来源枚举值 |
| `remark` | `varchar(255)` | 是 |  | 备注 |
| `sort_number` | `int4` | 是 |  | 排序号 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
