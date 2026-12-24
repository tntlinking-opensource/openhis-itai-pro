# yb_catalog_notice_line

| 项 | 说明 |
|----|------|
| 表名 | `yb_catalog_notice_line` |
| 域 | 医保（YB） |
| 说明 | 医保文件通知-明细行 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 31 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `doc_id` | `BIGINT` | 否 |  |  |
| `action` | `VARCHAR(32)` | 否 |  | ADD/MODIFY/STOP/PROVINCE_MODIFY/SET_PAY_CLASS/UNKNOWN |
| `list_type` | `VARCHAR(30)` | 是 |  |  |
| `hilist_code` | `VARCHAR(64)` | 是 |  |  |
| `project_code` | `VARCHAR(64)` | 是 |  |  |
| `hilist_name` | `VARCHAR(512)` | 是 |  |  |
| `begin_date` | `DATE` | 是 |  |  |
| `end_date` | `DATE` | 是 |  |  |
| `change_fields` | `VARCHAR(512)` | 是 |  |  |
| `chrgitm_lv` | `VARCHAR(8)` | 是 |  |  |
| `lmt_used_flag` | `VARCHAR(8)` | 是 |  |  |
| `lmt_scope` | `VARCHAR(512)` | 是 |  |  |
| `price_limit_amt` | `NUMERIC(18, 4)` | 是 |  |  |
| `overlmt_dspo_way` | `VARCHAR(8)` | 是 |  |  |
| `dual_channel_flag` | `VARCHAR(8)` | 是 |  |  |
| `payload_json` | `TEXT` | 是 |  | 整行规范化 JSON，保留全部原列 |
| `sheet_name` | `VARCHAR(128)` | 是 |  |  |
| `row_no` | `INT` | 是 |  |  |
| `match_status` | `VARCHAR(32)` | 是 |  |  |
| `apply_result` | `VARCHAR(32)` | 是 |  |  |
| `line_status` | `VARCHAR(32)` | 否 | 'ACTIVE' | ACTIVE/SUPERSEDED |
| `warning_message` | `VARCHAR(1024)` | 是 |  |  |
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
