# fin_payment_rec_static

| 项 | 说明 |
|----|------|
| 表名 | `fin_payment_rec_static` |
| 域 | 财务（FIN） |
| 说明 | 财务 payment rec static |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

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
| `method_code` | `varchar(255)` | 否 |  | 支付分类统计快照 |
| `type_code` | `varchar(255)` | 否 |  | 类型编码 |
| `type_name` | `varchar(255)` | 是 |  | 类型名称 |
| `amount` | `numeric(19,6)` | 否 |  | 金额 |
| `charge_item_ids` | `text` | 是 |  | 收费项ids |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
