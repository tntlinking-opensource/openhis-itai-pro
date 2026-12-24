# cus_price_adjustment

| 项 | 说明 |
|----|------|
| 表名 | `cus_price_adjustment` |
| 域 | 自定义（CUS） |
| 说明 | 调价单项目行（同 bus_no 多行） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 25 |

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
| `bus_no` | `varchar(255)` | 否 |  | 调价单号 |
| `item_table` | `varchar(255)` | 否 |  | 项目物理表（药品/耗材定义表） |
| `item_id` | `int8` | 否 |  | 项目定义主键 |
| `new_purchase_amount` | `numeric(19, 6)` | 是 |  | 目标进价（可空表示不调进价） |
| `new_selling_amount` | `numeric(19, 6)` | 是 |  | 目标售价（可空表示不调售价） |
| `adjustment_reason` | `varchar(255)` | 否 |  | 调价原因 |
| `adjustment_time` | `timestamp(6)` | 否 |  | 调价时间 |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举值 |
| `submitter_id` | `int8` | 是 |  | submitter标识 |
| `submit_time` | `timestamp(6)` | 是 |  | submit时间 |
| `approver_id` | `int8` | 是 |  | approver标识 |
| `approve_time` | `timestamp(6)` | 是 |  | approve时间 |
| `approve_comment` | `varchar(255)` | 是 |  | 审批意见 |
| `operator_id` | `int8` | 否 |  | 操作人标识 |
| `org_id` | `int8` | 否 |  | 机构标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
