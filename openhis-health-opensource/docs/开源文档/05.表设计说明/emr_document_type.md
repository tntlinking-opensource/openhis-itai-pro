# emr_document_type

| 项 | 说明 |
|----|------|
| 表名 | `emr_document_type` |
| 域 | 电子病历（EMR） |
| 说明 | 电子病历 document type |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `code` | `VARCHAR(32)` | 否 |  | 文书类型配置 |
| `name` | `VARCHAR(64)` | 否 |  | 文书类型名称 |
| `default_template_id` | `BIGINT` | 是 |  | 默认模板 ID |
| `is_enabled` | `BOOLEAN` | 否 | TRUE | 是否启用 |
| `sort_order` | `INT` | 是 |  | 排序 |
| `category_code` | `VARCHAR(32)` | 是 |  | 文书分类：OUTPATIENT=门诊病历 / INPATIENT=住院病历 / NOTICE=告知书 / SURGERY=手术病历 / OTHER=其他 |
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
