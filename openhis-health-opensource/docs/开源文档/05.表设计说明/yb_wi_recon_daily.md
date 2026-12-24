# yb_wi_recon_daily

| 项 | 说明 |
|----|------|
| 表名 | `yb_wi_recon_daily` |
| 域 | 医保（YB） |
| 说明 | — |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 26 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `contract_id` | `BIGINT` | 否 |  |  |
| `contract_bus_no` | `VARCHAR(64)` | 否 |  |  |
| `recon_day` | `DATE` | 否 |  |  |
| `medfee_sumamt` | `NUMERIC(18, 2)` | 是 |  |  |
| `fund_pay_sumamt` | `NUMERIC(18, 2)` | 是 |  |  |
| `psn_cash_pay` | `NUMERIC(18, 2)` | 是 |  |  |
| `payment_medfee` | `NUMERIC(18, 2)` | 是 |  |  |
| `payment_hifp` | `NUMERIC(18, 2)` | 是 |  |  |
| `payment_cash` | `NUMERIC(18, 2)` | 是 |  |  |
| `setl_count` | `INT` | 是 |  |  |
| `unbalanced_count` | `INT` | 是 |  |  |
| `local_status` | `VARCHAR(16)` | 否 | 'pending' |  |
| `confirmed` | `BOOLEAN` | 否 | FALSE |  |
| `platform_medfee` | `NUMERIC(18, 2)` | 是 |  |  |
| `platform_hifp` | `NUMERIC(18, 2)` | 是 |  |  |
| `platform_cash` | `NUMERIC(18, 2)` | 是 |  |  |
| `recon_scope` | `VARCHAR(16)` | 是 |  |  |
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
