# yb_catalog_notice_doc

| 项 | 说明 |
|----|------|
| 表名 | `yb_catalog_notice_doc` |
| 域 | 医保（YB） |
| 说明 | 医保文件通知-文件头 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 28 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `contract_id` | `BIGINT` | 是 |  |  |
| `doc_kind` | `VARCHAR(32)` | 否 |  | CATALOG_DELTA / PAYMENT_MAP |
| `category` | `VARCHAR(32)` | 否 |  |  |
| `title` | `VARCHAR(256)` | 是 |  |  |
| `source_filename` | `VARCHAR(512)` | 是 |  |  |
| `source_file_hash` | `VARCHAR(64)` | 否 |  | 标准落地包内容 SHA-256，租户内去重 |
| `canonical_pack_uri` | `VARCHAR(1024)` | 否 |  | 标准落地包存储位置（必留） |
| `source_file_uri` | `VARCHAR(1024)` | 是 |  |  |
| `notice_date` | `DATE` | 是 |  |  |
| `effective_date` | `DATE` | 是 |  |  |
| `parse_status` | `VARCHAR(32)` | 否 |  | PENDING/PARSED/PARSE_FAILED/PARTIAL |
| `apply_status` | `VARCHAR(32)` | 否 |  | NOT_APPLIED/APPLIED/REVOKED |
| `sheet_summary_json` | `TEXT` | 是 |  |  |
| `error_message` | `VARCHAR(1024)` | 是 |  |  |
| `imported_by` | `BIGINT` | 是 |  |  |
| `imported_at` | `TIMESTAMP` | 是 |  |  |
| `applied_by` | `BIGINT` | 是 |  |  |
| `applied_at` | `TIMESTAMP` | 是 |  |  |
| `line_count` | `INT` | 否 | 0 |  |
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
