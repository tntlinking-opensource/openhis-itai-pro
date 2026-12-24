# yb_catalog_notice_compliance_report

| 项 | 说明 |
|----|------|
| 表名 | `yb_catalog_notice_compliance_report` |
| 域 | 医保（YB） |
| 说明 | 医保文件通知-合规校验报告（覆盖最新语义由查询取 ran_at 最大） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `contract_id` | `BIGINT` | 是 |  |  |
| `list_type` | `VARCHAR(30)` | 是 |  |  |
| `summary_json` | `TEXT` | 是 |  |  |
| `issues_json` | `TEXT` | 是 |  |  |
| `issue_count` | `INT` | 否 | 0 |  |
| `ran_at` | `TIMESTAMP` | 否 |  |  |
| `ran_by` | `BIGINT` | 是 |  |  |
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
