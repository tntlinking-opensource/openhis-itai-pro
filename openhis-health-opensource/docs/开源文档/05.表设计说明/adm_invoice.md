# adm_invoice

| 项 | 说明 |
|----|------|
| 表名 | `adm_invoice` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 invoice |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 22 |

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
| `patient_id` | `int8` | 是 |  | 票据聚合根：草稿开具等写侧由 { com.zxplat.domain.administration.invoice.service.InvoiceDomainService} 编排 |
| `reconciliation_id` | `int8` | 是 |  | reconciliation 标识 |
| `payment_id` | `int8` | 是 |  | payment 标识 |
| `bus_no` | `varchar(255)` | 是 |  | 业务流水号（新建必填） |
| `bill_no` | `varchar(255)` | 是 |  | bill 编号 |
| `type_code` | `varchar(255)` | 是 |  | type 代码 |
| `cancelled_reason` | `varchar(255)` | 是 |  | cancelled原因 |
| `charge_item_ids` | `text` | 是 |  | 收费项ids |
| `payment_terms` | `varchar(255)` | 是 |  | 支付terms |
| `amount` | `numeric(19,6)` | 是 |  | 金额 |
| `status_enum` | `varchar(255)` | 是 |  | status 枚举值 |
| `issued_at` | `timestamptz(6)` | 是 |  | issued 时间 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
