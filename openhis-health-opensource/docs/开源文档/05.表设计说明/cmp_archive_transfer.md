# cmp_archive_transfer

| 项 | 说明 |
|----|------|
| 表名 | `cmp_archive_transfer` |
| 域 | 校务（Campus） |
| 说明 | 学生转院/教职工调岗记录（查看时间线） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 25 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 否 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `subject_type_enum` | `varchar(32)` | 否 |  |  |
| `subject_id` | `int8` | 否 |  |  |
| `patient_id` | `int8` | 是 |  |  |
| `transfer_type_enum` | `varchar(32)` | 否 |  |  |
| `effective_date` | `date` | 否 |  |  |
| `from_campus_code` | `varchar(64)` | 是 |  |  |
| `to_campus_code` | `varchar(64)` | 是 |  |  |
| `from_college_id` | `int8` | 是 |  |  |
| `to_college_id` | `int8` | 是 |  |  |
| `from_department_id` | `int8` | 是 |  |  |
| `to_department_id` | `int8` | 是 |  |  |
| `reason` | `varchar(512)` | 是 |  |  |
| `external_ref` | `varchar(128)` | 是 |  |  |
| `transfer_source_enum` | `varchar(32)` | 否 |  |  |
| `operator_id` | `int8` | 是 |  |  |
| `operator_name` | `varchar(128)` | 是 |  |  |
| `operate_time` | `timestamptz(6)` | 否 |  |  |
| `change_log_batch_id` | `varchar(64)` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
