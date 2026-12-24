# cln_allergy_intolerance

| 项 | 说明 |
|----|------|
| 表名 | `cln_allergy_intolerance` |
| 域 | 临床（CLN） |
| 说明 | 临床 allergy intolerance |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 30 |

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
| `request_id` | `int8` | 是 |  | 申请标识；皮试记录必填，主诉过敏史与无已知过敏为空 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `medication_id` | `int8` | 是 |  | 药品标识 |
| `lot_number` | `varchar(255)` | 是 |  | 批号 |
| `clinical_status_enum` | `varchar(255)` | 否 |  | clinical状态枚举值 |
| `verification_status_enum` | `varchar(255)` | 否 |  | verification状态枚举值 |
| `type_enum` | `varchar(255)` | 是 |  | 来源类型：skin_test 皮试、declared 主诉登记、nkda 无已知过敏 |
| `category_code` | `varchar(255)` | 是 |  | category编码 |
| `criticality_enum` | `varchar(255)` | 是 |  | criticality枚举值 |
| `code` | `varchar(255)` | 是 |  | 编码 |
| `description` | `varchar(255)` | 是 |  | 描述 |
| `severity_enum` | `varchar(255)` | 是 |  | severity枚举值 |
| `onset_date_time` | `timestamptz(6)` | 是 |  | onset日期时间 |
| `recorded_date` | `timestamptz(6)` | 是 |  | 记录日期 |
| `last_reaction_occurrence` | `timestamptz(6)` | 是 |  | 末次反应发生时间 |
| `exposure_route` | `varchar(255)` | 是 |  | 暴露途径 |
| `practitioner_id` | `int8` | 是 |  | 医护人员标识 |
| `check_practitioner_id` | `int8` | 是 |  | check医护人员标识 |
| `note` | `varchar(255)` | 是 |  | 备注说明 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
