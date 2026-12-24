# yb_settlement_reversal

| 项 | 说明 |
|----|------|
| 表名 | `yb_settlement_reversal` |
| 域 | 医保（YB） |
| 说明 | 医保结算reversal |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `settlement_record_id` | `BIGINT` | 否 |  | 结算记录标识 |
| `revoke_setl_id` | `VARCHAR(30)` | 是 |  | revoke结算标识 |
| `mdtrt_id` | `VARCHAR(30)` | 否 |  | 就诊标识 |
| `psn_no` | `VARCHAR(30)` | 否 |  | psn编号 |
| `encounter_class` | `VARCHAR(8)` | 否 |  | 就诊class |
| `medfee_sumamt` | `NUMERIC(18, 2)` | 是 |  | 医疗费总额 |
| `fund_pay_sumamt` | `NUMERIC(18, 2)` | 是 |  | fund支付sumamt |
| `acct_pay` | `NUMERIC(18, 2)` | 是 |  | acct支付 |
| `psn_cash_pay` | `NUMERIC(18, 2)` | 是 |  | psncash支付 |
| `fund_breakdown_json` | `TEXT` | 是 |  | 基金分项JSON |
| `reversed_at` | `TIMESTAMP` | 否 |  | reversed时间 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `invoke_log_id` | `BIGINT` | 是 |  | 调用日志标识 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
