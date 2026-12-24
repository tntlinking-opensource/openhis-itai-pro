# cmp_patient_staff

| 项 | 说明 |
|----|------|
| 表名 | `cmp_patient_staff` |
| 域 | 校务（Campus） |
| 说明 | 教职工档案（工号主键；医疗证可空） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 27 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 否 |  |  |
| `org_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `patient_id` | `int8` | 是 |  |  |
| `name` | `varchar(128)` | 否 |  |  |
| `py_str` | `varchar(64)` | 是 |  |  |
| `wb_str` | `varchar(64)` | 是 |  |  |
| `gender_enum` | `varchar(32)` | 是 |  |  |
| `id_card` | `varchar(32)` | 是 |  |  |
| `phone` | `varchar(32)` | 是 |  |  |
| `employee_no` | `varchar(64)` | 否 |  | 工号（← peis work_id） |
| `medical_code` | `varchar(64)` | 是 |  | 医疗证号（可空；有则唯一） |
| `department_id` | `int8` | 否 |  |  |
| `campus_site_id` | `int8` | 否 |  |  |
| `staff_type_enum` | `varchar(32)` | 是 |  |  |
| `valid_from` | `timestamptz(6)` | 是 |  |  |
| `valid_to` | `timestamptz(6)` | 是 |  |  |
| `job_status_enum` | `varchar(32)` | 否 | 'ACTIVE' |  |
| `active_flag` | `bool` | 否 | true |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
