# upc_bpc_order

| 项 | 说明 |
|----|------|
| 表名 | `upc_bpc_order` |
| 域 | 银联 BPC |
| 说明 | upc_bpc_order |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 23 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `payment_id` | `BIGINT` | 否 |  | 支付标识 |
| `detail_index` | `INT` | 否 | 0 | 明细index |
| `mer_trade_no` | `VARCHAR(64)` | 否 |  | mertrade编号 |
| `trade_no` | `VARCHAR(64)` | 是 |  | trade编号 |
| `tran_type` | `VARCHAR(8)` | 否 |  | tran类型 |
| `txn_amt_fen` | `BIGINT` | 否 |  | 院内下单金额（分）；不被 POS 实付覆盖 |
| `paid_amt_fen` | `BIGINT` | 是 |  | 银联/POS 回传实付金额（分）；可小于下单 txn_amt_fen |
| `pay_type` | `VARCHAR(16)` | 是 |  | 支付类型 |
| `status` | `VARCHAR(16)` | 否 |  | 状态 |
| `resp_code` | `VARCHAR(8)` | 是 |  | resp编码 |
| `resp_msg` | `VARCHAR(256)` | 是 |  | 响应消息 |
| `profile_id` | `VARCHAR(32)` | 否 |  | profile标识 |
| `pos_no` | `VARCHAR(32)` | 是 |  | pos编号 |
| `scan_code_digest` | `VARCHAR(64)` | 是 |  | scan编码digest |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 软删时间 |
| `deleted_by` | `BIGINT` | 是 |  | 软删操作人 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
