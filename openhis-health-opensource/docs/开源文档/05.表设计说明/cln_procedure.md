# cln_procedure

| 项 | 说明 |
|----|------|
| 表名 | `cln_procedure` |
| 域 | 临床（CLN） |
| 说明 | 临床 procedure |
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
| `request_id` | `int8` | 否 |  | 申请标识 |
| `request_table` | `varchar(255)` | 否 |  | 申请table |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举值 |
| `status_reason_text` | `varchar(255)` | 是 |  | 状态原因文本 |
| `category_enum` | `varchar(255)` | 否 |  | category枚举值 |
| `procedure_code` | `varchar(255)` | 是 |  | 处置编码 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `occurrence_time` | `timestamptz(6)` | 是 |  | occurrence时间 |
| `occurrence_period` | `varchar(255)` | 是 |  | 发生时段 |
| `occurrence_age` | `varchar(255)` | 是 |  | 发生年龄 |
| `occurrence_text` | `varchar(255)` | 是 |  | occurrence文本 |
| `recorded_time` | `timestamptz(6)` | 是 |  | 记录时间 |
| `recorder_id` | `int8` | 是 |  | 记录人标识 |
| `report_flag` | `bool` | 是 |  | 报表标志位 |
| `reported_patient_id` | `int8` | 是 |  | reported患者标识 |
| `org_id` | `int8` | 是 |  | 机构标识 |
| `location_id` | `int8` | 是 |  | 位置/科室标识 |
| `reason_text` | `varchar(255)` | 是 |  | 原因文本 |
| `body_site_json` | `varchar(255)` | 是 |  | 身体siteJSON |
| `body_structure_id` | `int8` | 是 |  | 身体结构标识 |
| `result_text` | `varchar(255)` | 是 |  | result文本 |
| `report_json` | `varchar(255)` | 是 |  | 报表JSON |
| `complication_json` | `varchar(255)` | 是 |  | 并发症JSON |
| `follow_up_json` | `varchar(255)` | 是 |  | 随访JSON |
| `group_id` | `int8` | 是 |  | 分组标识 |
| `refund_id` | `int8` | 是 |  | refund标识 |
| `occurrence_slot_active` | `bool` | 否 | true | 计划点占用标记；CANCEL 对冲后释放，允许同 occurrence 再执行 |
| `procedure_time` | `timestamptz(6)` | 是 |  | 手术时间（申请可预填后拷贝；护士站手术执行弹窗可改；禁止写入/混用 occurrence_time） |
| `anesthesia_start_time` | `timestamptz(6)` | 是 |  | 麻醉开始时间（护士站麻醉执行弹窗；医生开立不填；可空） |
| `anesthesia_end_time` | `timestamptz(6)` | 是 |  | 麻醉结束时间（护士站麻醉执行弹窗；医生开立不填；可空） |
| `incision_type_code` | `varchar(64)` | 是 |  | 切口类别（术中可填；可空） |
| `send_lab_flag` | `bool` | 是 |  | 是否送检（术中可填；可空） |
| `specimen` | `varchar(500)` | 是 |  | 样本（护士可填；与备注分列；可空） |
| `note` | `varchar(500)` | 是 |  | 备注（护士可填；与样本分列；可空） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
