# emr_document_edit_application

| 项 | 说明 |
|----|------|
| 表名 | `emr_document_edit_application` |
| 域 | 电子病历（EMR） |
| 说明 | 文书编辑申请（EMR 域；与病案首页编辑申请分表） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 25 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |
| `created_at` | `TIMESTAMP` | 否 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |
| `document_id` | `BIGINT` | 否 |  | emr_document.id |
| `encounter_id` | `VARCHAR(64)` | 否 |  |  |
| `organization_id` | `BIGINT` | 否 |  |  |
| `encounter_class_code` | `VARCHAR(32)` | 是 |  |  |
| `status_enum` | `VARCHAR(32)` | 否 |  | DRAFTING / PENDING_REVIEW / APPROVED / REJECTED |
| `apply_reason` | `VARCHAR(500)` | 否 |  |  |
| `reject_reason` | `VARCHAR(500)` | 是 |  |  |
| `from_version` | `INTEGER` | 否 |  | 创建时文书 version_no |
| `to_version` | `INTEGER` | 是 |  | 交审后目标版本 |
| `old_content_json` | `TEXT` | 否 |  | 创建时文书快照 |
| `new_content_json` | `TEXT` | 否 |  | 工作稿 |
| `applicant_id` | `BIGINT` | 否 |  |  |
| `applied_at` | `TIMESTAMP` | 否 |  |  |
| `submitted_at` | `TIMESTAMP` | 是 |  |  |
| `reviewer_id` | `BIGINT` | 是 |  |  |
| `reviewed_at` | `TIMESTAMP` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
