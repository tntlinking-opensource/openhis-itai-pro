# peis_recheck_task

| 项 | 说明 |
|----|------|
| 表名 | `peis_recheck_task` |
| 域 | 体检（PEIS） |
| 说明 | 体检复查任务（Peis 04 §4.5 方案 A 本地 Task 语义，待 WKF Task 迁入） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 是 |  |  |
| `org_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz` | 否 |  |  |
| `updated_at` | `timestamptz` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `encounter_id` | `int8` | 否 |  |  |
| `patient_id` | `int8` | 是 |  |  |
| `status_enum` | `varchar(64)` | 否 | 'requested' |  |
| `reason` | `varchar(512)` | 是 |  |  |
| `diagnostic_report_id` | `int8` | 是 |  |  |
| `completed_at` | `timestamptz` | 是 |  |  |
| `completed_by` | `int8` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
