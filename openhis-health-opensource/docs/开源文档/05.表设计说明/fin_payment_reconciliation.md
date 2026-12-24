# fin_payment_reconciliation

| 项 | 说明 |
|----|------|
| 表名 | `fin_payment_reconciliation` |
| 域 | 财务（FIN） |
| 说明 | 财务 payment reconciliation |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 37 |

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
| `status_enum` | `varchar(255)` | 否 |  | 支付流水聚合根 |
| `relation_id` | `int8` | 是 |  | relation 标识 |
| `payment_no` | `varchar(255)` | 否 |  | payment 编号 |
| `payment_enum` | `varchar(255)` | 否 |  | payment 枚举值 |
| `kind_enum` | `varchar(255)` | 否 |  | kind 枚举值 |
| `enterer_id` | `int8` | 否 |  | enterer 标识 |
| `issuer_enum` | `varchar(255)` | 是 |  | issuer 枚举值 |
| `patient_id` | `int8` | 否 |  | patient 标识 |
| `practitioner_id` | `int8` | 是 |  | practitioner 标识 |
| `outcome_enum` | `varchar(255)` | 是 |  | outcome 枚举值 |
| `location_id` | `int8` | 是 |  | location 标识 |
| `expiration_date` | `timestamptz(6)` | 是 |  | expiration日期 |
| `tendered_amount` | `numeric(19,6)` | 否 |  | tendered 金额（元，与库 numeric(19,6) 一致） |
| `returned_amount` | `numeric(19,6)` | 是 |  | returned 金额 |
| `display_amount` | `numeric(19,6)` | 否 |  | display 金额 |
| `print_count` | `int4` | 否 |  | print 数量 |
| `contract_no` | `varchar(255)` | 是 |  | contract 编号 |
| `charge_item_ids` | `text` | 否 |  | 收费项ids |
| `encounter_id` | `int8` | 否 |  | encounter 标识 |
| `bill_date` | `timestamptz(6)` | 是 |  | bill日期 |
| `invoice_id` | `int8` | 是 |  | invoice 标识 |
| `account_id` | `int8` | 是 |  | account 标识 |
| `yb_clear_flag` | `bool` | 是 |  | ybClear 标志位 |
| `cashier_settlement_id` | `int8` | 是 |  | 收费员交账头 ID；非空表示已交账 |
| `discount_package_bus_no` | `varchar(32)` | 是 |  | 本笔折扣套餐 bus_no；空=未用套餐 |
| `cashier_discount_rate` | `numeric(19,6)` | 是 |  | 本笔折率快照；金额类为空 |
| `cashier_discount_amount` | `numeric(19,6)` | 是 |  | 本笔优惠合计（折率=行优惠之和，金额=整单抹零）；与 DISCOUNT 旁证一致 |

## 备注

- 字段来自当前仓库 Flyway DDL；折扣三列见 health `V25__fin_payment_discount_package_audit.sql`。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
