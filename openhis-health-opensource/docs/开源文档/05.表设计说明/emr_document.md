# emr_document

| 项 | 说明 |
|----|------|
| 表名 | `emr_document` |
| 域 | 电子病历（EMR） |
| 说明 | 电子病历 document |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 23 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `patient_id` | `VARCHAR(64)` | 是 |  | 电子病历文书实体 |
| `encounter_id` | `VARCHAR(64)` | 是 |  | 就诊 ID |
| `document_type_code` | `VARCHAR(32)` | 是 |  | 文书类型编码，如入院记录、病程记录等 |
| `title` | `VARCHAR(256)` | 是 |  | 文档标题 |
| `content` | `TEXT` | 是 |  | 文档正文内容，Canvas 信封 JSON（engine=canvas-editor） |
| `status` | `VARCHAR(32)` | 是 |  | DRAFT / PENDING_ARCHIVE / ARCHIVED |
| `source_template_id` | `BIGINT` | 是 |  | 创建文书时使用的模板 ID |
| `organization_id` | `BIGINT` | 是 |  | 书写时科室（创建写入；转科不改写） |
| `version_no` | `INTEGER` | 否 | 1 | 业务版本：创建=1；首次归档不升；编辑审核通过+1 |
| `archive_submitted_by` | `BIGINT` | 是 |  | 提交归档人 |
| `archive_submitted_at` | `TIMESTAMP` | 是 |  | 提交归档时间 |
| `archive_approved_by` | `BIGINT` | 是 |  | 归档审批同意人 |
| `archive_approved_at` | `TIMESTAMP` | 是 |  | 归档审批同意时间 |
| `archive_reject_reason` | `VARCHAR(500)` | 是 |  | 归档驳回原因 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
