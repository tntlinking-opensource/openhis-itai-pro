# yb_national_catalog_notice_overlay

| 项 | 说明 |
|----|------|
| 表名 | `yb_national_catalog_notice_overlay` |
| 域 | 医保（YB） |
| 说明 | 国家目录通知叠加（不改 13xx 镜像主列） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `contract_id` | `BIGINT` | 否 |  |  |
| `list_type` | `VARCHAR(30)` | 否 |  |  |
| `hilist_code` | `VARCHAR(64)` | 否 |  |  |
| `notice_avali_flag` | `VARCHAR(8)` | 是 |  | 通知口径可用：1 可用 / 0 停用 |
| `notice_end_date` | `DATE` | 是 |  |  |
| `notice_patch_json` | `TEXT` | 是 |  |  |
| `last_notice_doc_id` | `BIGINT` | 是 |  |  |
| `last_notice_line_id` | `BIGINT` | 是 |  |  |
| `effective_at` | `TIMESTAMP` | 是 |  |  |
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
