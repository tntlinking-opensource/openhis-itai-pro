# cus_price_adjustment_detail

| 项 | 说明 |
|----|------|
| 表名 | `cus_price_adjustment_detail` |
| 域 | 自定义（CUS） |
| 说明 | 调价批号明细（提交时快照盈亏） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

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
| `adjustment_id` | `int8` | 否 |  | 调价项目行主键 |
| `lot_number` | `varchar(255)` | 否 |  | 批号 |
| `quantity` | `numeric(18, 2)` | 否 |  | 提交时刻影响数量（拆零） |
| `old_purchase_amount` | `numeric(19, 6)` | 是 |  | 调前进价 |
| `old_selling_amount` | `numeric(19, 6)` | 是 |  | 调前售价 |
| `purchase_impact` | `numeric(19, 6)` | 是 |  | 进价盈亏 |
| `selling_impact` | `numeric(19, 6)` | 是 |  | 售价盈亏 |
| `location_id` | `int8` | 是 |  | 库位 Location.id；物流有库存时落库；诊疗/未入库/无库位可空；仅查询与日结按库过滤，不参与写价公式 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
