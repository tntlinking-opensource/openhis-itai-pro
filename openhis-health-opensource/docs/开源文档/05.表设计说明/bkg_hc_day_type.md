# bkg_hc_day_type

| 项 | 说明 |
|----|------|
| 表名 | `bkg_hc_day_type` |
| 域 | 预约（BKG） |
| 说明 | 日开放合同类型（含散客 WALK_IN） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 12 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 是 |  |  |
| `day_plan_id` | `BIGINT` | 否 |  |  |
| `contract_type_code` | `VARCHAR(32)` | 否 |  |  |
| `created_at` | `TIMESTAMPTZ` | 否 |  |  |
| `updated_at` | `TIMESTAMPTZ` | 是 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |
| `version` | `INT` | 否 | 0 |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
