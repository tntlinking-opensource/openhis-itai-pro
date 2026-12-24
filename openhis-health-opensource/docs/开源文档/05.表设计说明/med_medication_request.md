# med_medication_request

| 项 | 说明 |
|----|------|
| 表名 | `med_medication_request` |
| 域 | 药品（MED） |
| 说明 | 药品 medication request |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 83 |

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
| `prescription_no` | `varchar(255)` | 是 |  | 处方编号 |
| `group_id` | `int8` | 是 |  | 分组标识 |
| `package_id` | `int8` | 是 |  | package标识 |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举值 |
| `status_reason` | `int4` | 是 |  | 状态原因 |
| `status_changed_time` | `timestamptz(6)` | 是 |  | 状态changed时间 |
| `intent_enum` | `varchar(255)` | 是 |  | intent枚举值 |
| `category_enum` | `varchar(255)` | 是 |  | category枚举值 |
| `priority_enum` | `varchar(255)` | 是 |  | priority枚举值 |
| `perform_flag` | `bool` | 是 |  | perform标志位 |
| `medication_id` | `int8` | 否 |  | 药品标识 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `requester_id` | `int8` | 是 |  | 药品申请聚合根 |
| `location_id` | `int8` | 是 |  | 位置/科室标识 |
| `org_id` | `int8` | 是 |  | 开立科室组织主键（{ adm_organization.id}） |
| `perform_location` | `int8` | 是 |  | 发放药房库位主键（{ adm_location.id}）；与 { #orgId} 分列，禁止混存 |
| `perform_org` | `int8` | 是 |  | 执行机构 |
| `performer_enum` | `varchar(255)` | 是 |  | performer枚举值 |
| `performer_id` | `int8` | 是 |  | performer标识 |
| `device_def_id` | `int8` | 是 |  | 设备def标识 |
| `recorder_id` | `int8` | 是 |  | 记录人标识 |
| `req_opened_time` | `timestamptz(6)` | 是 |  | 开立时间（首次建草稿） |
| `req_authored_time` | `timestamptz(6)` | 是 |  | 签发时间 |
| `report_flag` | `bool` | 是 |  | 报表标志位 |
| `support_info` | `varchar(255)` | 是 |  | 辅助信息 |
| `reason_json` | `varchar(255)` | 是 |  | 原因JSON |
| `therapy_enum` | `varchar(255)` | 否 |  | therapy枚举值 |
| `effective_dose_start` | `timestamptz(6)` | 是 |  | effectivedose开始 |
| `quantity` | `numeric(18,6)` | 否 |  | 数量（拆零/最小单位；与 `dose` 同 6 位刻度） |
| `execute_num` | `int4` | 是 |  | 执行次数 |
| `unit_code` | `varchar(255)` | 否 |  | 单元编码 |
| `method_code` | `varchar(255)` | 否 |  | method编码 |
| `rate_code` | `varchar(255)` | 否 |  | rate编码 |
| `dose` | `numeric(18,6)` | 是 |  | 剂量 |
| `dose_unit_code` | `varchar(255)` | 是 |  | dose单元编码 |
| `max_dose` | `numeric(18,6)` | 是 |  | 最大剂量 |
| `first_dose` | `numeric(18,6)` | 是 |  | 字段：first dose |
| `first_dose_unit_code` | `varchar(255)` | 是 |  | firstdose单元编码 |
| `first_duration` | `varchar(255)` | 是 |  | first耗时 |
| `dispense_interval` | `varchar(255)` | 是 |  | 发药interval |
| `dispense_per_quantity` | `int4` | 是 |  | 发药per数量 |
| `dispense_per_duration` | `int4` | 是 |  | 发药per耗时 |
| `lot_number` | `varchar(255)` | 是 |  | 批号 |
| `trace_no` | `varchar(50000)` | 是 |  | 追踪编号 |
| `skin_test_flag` | `bool` | 是 |  | skintest标志位 |
| `infusion_flag` | `bool` | 是 |  | infusion标志位 |
| `speed_code` | `varchar(255)` | 是 |  | speed编码 |
| `contract_id` | `int8` | 是 |  | 合同标识 |
| `encounter_diagnosis_ids` | `varchar(2000)` | 是 |  | 绑定就诊诊断主键 CSV（有序，首位为主诊断 adm_encounter_diagnosis.id） |
| `performer_check_id` | `int8` | 是 |  | performercheck标识 |
| `check_time` | `timestamptz(6)` | 是 |  | check时间 |
| `stop_performer_check_id` | `int8` | 是 |  | 停嘱校对人（护士 Practitioner）；空表示停嘱待校或未停嘱 |
| `stop_check_time` | `timestamptz(6)` | 是 |  | 停嘱校对时间；与 stop_performer_check_id 成对 |
| `effective_dose_end` | `timestamptz(6)` | 是 |  | 服药计划结束时间 |
| `stop_time` | `timestamptz(6)` | 是 |  | 停嘱时间 |
| `stopper_id` | `int8` | 是 |  | 停嘱人（医务人员主键） |
| `refund_medicine_id` | `int8` | 是 |  | refundmedicine标识 |
| `rx_type_code` | `varchar(255)` | 是 |  | rx类型编码 |
| `yb_class_enum` | `varchar(255)` | 是 |  | 医保class枚举值 |
| `dosage_instruction` | `varchar(255)` | 是 |  | 用法说明 |
| `based_on_table` | `varchar(255)` | 是 |  | 依据表名 |
| `based_on_id` | `int8` | 是 |  | basedon标识 |
| `tcm_flag` | `bool` | 是 |  | tcm标志位 |
| `content_json` | `varchar(255)` | 是 |  | 内容JSON |
| `chinese_herbs_dose_quantity` | `numeric(18,2)` | 是 |  | chineseherbsdose数量 |
| `suffering_flag` | `bool` | 是 |  | suffering标志位 |
| `sort_number` | `int4` | 是 |  | 排序号 |
| `generate_source_enum` | `varchar(255)` | 是 |  | generate来源枚举值 |
| `remark` | `varchar(255)` | 是 |  | 备注 |
| `dose_schedule` | `varchar(500)` | 是 |  | 分次剂量序列（计量、逗号分隔；仅长期西药/中成药用量不一致；空=走 dose） |
| `quantity_schedule` | `varchar(500)` | 是 |  | 分次用量序列（拆零、逗号分隔；与 dose_schedule 同序同段数；空=走 quantity） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
