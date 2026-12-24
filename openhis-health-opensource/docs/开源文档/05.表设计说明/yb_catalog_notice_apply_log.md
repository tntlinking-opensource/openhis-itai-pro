# yb_catalog_notice_apply_log

| 项 | 说明 |
|----|------|
| 表名 | `yb_catalog_notice_apply_log` |
| 域 | 医保（YB） |
| 说明 | 医保文件通知-应用审计 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `doc_id` | `BIGINT` | 否 |  |  |
| `line_id` | `BIGINT` | 是 |  |  |
| `target_table` | `VARCHAR(64)` | 是 |  |  |
| `target_id` | `BIGINT` | 是 |  |  |
| `before_json` | `TEXT` | 是 |  |  |
| `after_json` | `TEXT` | 是 |  |  |
| `op` | `VARCHAR(64)` | 否 |  |  |
| `affected_refs_json` | `TEXT` | 是 |  | 关联单据（如未收费收费单列表） |
| `operator_id` | `BIGINT` | 是 |  |  |
| `operated_at` | `TIMESTAMP` | 否 |  |  |
| `created_at` | `TIMESTAMP` | 否 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
