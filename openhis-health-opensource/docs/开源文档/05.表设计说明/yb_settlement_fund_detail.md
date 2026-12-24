# yb_settlement_fund_detail

| 项 | 说明 |
|----|------|
| 表名 | `yb_settlement_fund_detail` |
| 域 | 医保（YB） |
| 说明 | 2207/2304 setldetail 基金分项明细 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `settlement_record_id` | `BIGINT` | 否 |  | 结算记录标识 |
| `fund_pay_type` | `VARCHAR(16)` | 是 |  | 基金支付类型（国家码，最长 16） |
| `fund_pay_type_name` | `VARCHAR(128)` | 是 |  | 基金支付类型名称 |
| `inscp_scp_amt` | `NUMERIC(18, 2)` | 是 |  | 符合政策范围金额 |
| `crt_payb_lmt_amt` | `NUMERIC(18, 2)` | 是 |  | 本次可支付限额金额 |
| `fund_payamt` | `NUMERIC(18, 2)` | 是 |  | 基金支付金额 |
| `setl_proc_info` | `TEXT` | 是 |  | 结算过程信息 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
