# yb_detail_audit_hit_line

| 项 | 说明 |
|----|------|
| 表名 | `yb_detail_audit_hit_line` |
| 域 | 医保（YB） |
| 说明 | 明细审核违规明细（judge_result_detail_dtos） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `jrd_id` | `VARCHAR(64)` | 否 |  | 平台明细 ID，3103 warn_rslt_id |
| `jr_id` | `VARCHAR(64)` | 否 |  |  |
| `rx_id` | `VARCHAR(64)` | 是 |  |  |
| `vola_item_type` | `VARCHAR(8)` | 是 |  |  |
| `vola_amt` | `NUMERIC(18, 4)` | 是 |  |  |
| `mdtrt_id` | `VARCHAR(64)` | 是 |  |  |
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
