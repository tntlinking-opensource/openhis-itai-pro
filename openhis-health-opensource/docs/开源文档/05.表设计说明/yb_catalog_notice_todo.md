# yb_catalog_notice_todo

| 项 | 说明 |
|----|------|
| 表名 | `yb_catalog_notice_todo` |
| 域 | 医保（YB） |
| 说明 | 医保文件通知-首页催办待办 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 20 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `todo_type` | `VARCHAR(32)` | 否 |  | STOP / PAY_CLASS |
| `hilist_code` | `VARCHAR(64)` | 是 |  |  |
| `project_code` | `VARCHAR(64)` | 是 |  |  |
| `product_name` | `VARCHAR(512)` | 是 |  |  |
| `effective_date` | `DATE` | 是 |  |  |
| `doc_id` | `BIGINT` | 是 |  |  |
| `line_id` | `BIGINT` | 是 |  |  |
| `status` | `VARCHAR(32)` | 否 |  | OPEN / CLOSED |
| `close_reason` | `VARCHAR(512)` | 是 |  |  |
| `closed_by` | `BIGINT` | 是 |  |  |
| `closed_at` | `TIMESTAMP` | 是 |  |  |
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
