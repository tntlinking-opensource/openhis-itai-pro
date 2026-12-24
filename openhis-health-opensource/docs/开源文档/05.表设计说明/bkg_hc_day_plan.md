# bkg_hc_day_plan

| 项 | 说明 |
|----|------|
| 表名 | `bkg_hc_day_plan` |
| 域 | 预约（BKG） |
| 说明 | 体检号源日计划 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 14 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 是 |  |  |
| `organization_id` | `BIGINT` | 否 |  |  |
| `plan_date` | `DATE` | 否 |  |  |
| `rest_flag` | `BOOLEAN` | 否 | FALSE | 整日休息时所有类型不可约 |
| `remark` | `VARCHAR(256)` | 是 |  |  |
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
