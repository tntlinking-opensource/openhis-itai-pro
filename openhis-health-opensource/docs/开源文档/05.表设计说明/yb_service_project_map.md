# yb_service_project_map

| 项 | 说明 |
|----|------|
| 表名 | `yb_service_project_map` |
| 域 | 医保（YB） |
| 说明 | 01* 物价项目码与国家目录编码映射 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `project_code` | `VARCHAR(64)` | 否 |  |  |
| `hilist_code` | `VARCHAR(64)` | 是 |  |  |
| `status` | `VARCHAR(32)` | 否 |  | MAPPED/PENDING |
| `notice_doc_id` | `BIGINT` | 是 |  |  |
| `notice_line_id` | `BIGINT` | 是 |  |  |
| `mapped_at` | `TIMESTAMP` | 是 |  |  |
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
