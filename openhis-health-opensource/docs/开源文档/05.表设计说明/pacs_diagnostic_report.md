# pacs_diagnostic_report

| 项 | 说明 |
|----|------|
| 表名 | `pacs_diagnostic_report` |
| 域 | 影像（PACS） |
| 说明 | 检查报告聚合根 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `work_item_id` | `int8` | 否 |  | 关联检查工单 |
| `patient_id` | `int8` | 否 |  |  |
| `encounter_id` | `int8` | 否 |  |  |
| `organization_id` | `int8` | 是 |  |  |
| `service_request_id` | `int8` | 是 |  |  |
| `status_enum` | `varchar(32)` | 否 |  | 报告状态 code |
| `findings` | `text` | 是 |  | 所见 |
| `conclusion` | `text` | 是 |  | 结论 |
| `pdf_storage_key` | `varchar(512)` | 是 |  | PDF 对象存储键 |
| `author_practitioner_id` | `int8` | 是 |  |  |
| `submitted_at` | `timestamptz(6)` | 是 |  | 提交待审时间；与 preliminary 组合表示待审 |
| `submitted_by` | `int8` | 是 |  |  |
| `issued_at` | `timestamptz(6)` | 是 |  |  |
| `auditor_practitioner_id` | `int8` | 是 |  |  |
| `amended_from_id` | `int8` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
