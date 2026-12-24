# mrms_homepage_edit_application

| 项 | 说明 |
|----|------|
| 表名 | `mrms_homepage_edit_application` |
| 域 | 病案（MRMS） |
| 说明 | 病案首页编辑申请（MRMS 域；与 EMR 文书编辑申请分表） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 否 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `case_record_id` | `int8` | 否 |  | 病案主档 id |
| `encounter_id` | `int8` | 否 |  | 住院就诊 id |
| `status_enum` | `varchar(32)` | 否 |  | DRAFTING / PENDING_REVIEW / APPROVED / REJECTED |
| `apply_reason` | `varchar(500)` | 否 |  | 申请修改原因 |
| `reject_reason` | `varchar(500)` | 是 |  | 驳回原因（驳回时必填） |
| `from_version` | `int4` | 否 |  | 创建时首页 version_no |
| `to_version` | `int4` | 是 |  | 交审后目标版本=from+1 |
| `old_content_json` | `text` | 否 |  | 创建时首页可编辑分区全量快照 |
| `new_content_json` | `text` | 否 |  | 工作稿；同意后回写（跳过费用） |
| `applicant_id` | `int8` | 否 |  |  |
| `applied_at` | `timestamptz(6)` | 否 |  |  |
| `submitted_at` | `timestamptz(6)` | 是 |  |  |
| `reviewer_id` | `int8` | 是 |  |  |
| `reviewed_at` | `timestamptz(6)` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
