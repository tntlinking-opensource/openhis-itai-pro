# fin_payment_rec_detail

| 项 | 说明 |
|----|------|
| 表名 | `fin_payment_rec_detail` |
| 域 | 财务（FIN） |
| 说明 | 财务 payment rec detail |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 26 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `reconciliation_id` | `int8` | 否 |  | 对账标识 |
| `predecessor_id` | `int8` | 是 |  | predecessor标识 |
| `target_enum` | `varchar(255)` | 是 |  | target枚举值 |
| `account_id` | `int8` | 否 |  | 账户标识 |
| `account_code` | `varchar(255)` | 是 |  | 账户编码 |
| `pay_enum` | `varchar(255)` | 否 |  | 支付枚举值 |
| `pay_level_enum` | `varchar(255)` | 是 |  | 支付level枚举值 |
| `amount` | `numeric(19,6)` | 否 |  | 金额 |
| `return_amount` | `numeric(19,6)` | 是 |  | return金额 |
| `charge_amount` | `numeric(19,6)` | 是 |  | 收费金额 |
| `pay_trans_no` | `varchar(255)` | 是 |  | 支付trans编号 |
| `pay_trans_text` | `varchar(255)` | 是 |  | 支付trans文本 |
| `pay_trans_date` | `timestamptz(6)` | 是 |  | 支付trans日期 |
| `before_balance` | `numeric(19,6)` | 是 |  | before余额 |
| `after_balance` | `numeric(19,6)` | 是 |  | after余额 |
| `result_enum` | `varchar(255)` | 否 |  | result枚举值 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
