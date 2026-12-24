# cln_condition

| 项 | 说明 |
|----|------|
| 表名 | `cln_condition` |
| 域 | 临床（CLN） |
| 说明 | 临床 condition |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 33 |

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
| `verification_status_enum` | `varchar(255)` | 是 |  | verification状态枚举值 |
| `clinical_status_enum` | `varchar(255)` | 是 |  | clinical状态枚举值 |
| `category_enum` | `varchar(255)` | 是 |  | category枚举值 |
| `severity_enum` | `varchar(255)` | 是 |  | severity枚举值 |
| `bus_no` | `varchar(255)` | 是 |  | 业务编号 |
| `body_site_json` | `varchar(255)` | 是 |  | 身体siteJSON |
| `body_structure_id` | `int8` | 是 |  | 身体结构标识 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `description` | `varchar(255)` | 是 |  | 描述 |
| `onset_datetime` | `timestamptz(6)` | 是 |  | 发病时间 |
| `onset_age` | `int4` | 是 |  | 发病年龄 |
| `onset_text` | `varchar(255)` | 是 |  | onset文本 |
| `abatement_datetime` | `timestamptz(6)` | 是 |  | 缓解时间 |
| `abatement_age` | `int4` | 是 |  | 缓解年龄 |
| `abatement_string` | `varchar(255)` | 是 |  | 缓解描述 |
| `recorded_datetime` | `timestamptz(6)` | 是 |  | 记录datetime |
| `recorder_id` | `int8` | 是 |  | 记录人标识 |
| `stage_summary_text` | `varchar(255)` | 是 |  | stagesummary文本 |
| `evidence` | `varchar(255)` | 是 |  | 临床证据 |
| `yb_no` | `varchar(255)` | 是 |  | 医保编号 |
| `definition_id` | `int8` | 是 |  | 定义标识 |
| `tcm_flag` | `bool` | 是 |  | tcm标志位 |
| `encounter_id` | `int8` | 是 |  | 诊断记录聚合根 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
