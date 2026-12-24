# fin_payment_yb_settlement

| 项 | 说明 |
|----|------|
| 表名 | `fin_payment_yb_settlement` |
| 域 | 财务（FIN） |
| 说明 | 支付流水关联的医保正式结算凭证（一行一个 setl_id） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `reconciliation_id` | `BIGINT` | 否 |  | 对账标识 |
| `setl_id` | `VARCHAR(30)` | 否 |  | 平台 setl_id |
| `chrg_bchno` | `VARCHAR(30)` | 是 |  | 收费批次号 |
| `mdtrt_id` | `VARCHAR(30)` | 是 |  | 就诊标识 |
| `settlement_record_id` | `BIGINT` | 是 |  | yb_settlement_record.id（CHS 侧） |
| `account_id` | `BIGINT` | 是 |  | 账户标识 |
| `status` | `VARCHAR(16)` | 否 | 'CONFIRMED' | 状态 |
| `created_at` | `TIMESTAMPTZ` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMPTZ` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
