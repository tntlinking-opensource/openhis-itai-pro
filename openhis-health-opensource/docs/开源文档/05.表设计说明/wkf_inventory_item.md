# wkf_inventory_item

| 项 | 说明 |
|----|------|
| 表名 | `wkf_inventory_item` |
| 域 | 工作流与供应（WKF） |
| 说明 | 工作流 inventory item |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 30 |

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
| `category_code` | `varchar(255)` | 是 |  | 库存项聚合根（DM-WKF-008） |
| `item_table` | `varchar(255)` | 否 |  | 物品定义表名 |
| `item_id` | `int8` | 否 |  | 物品定义标识 |
| `name` | `varchar(255)` | 否 |  | 物品名称（冗余） |
| `py_str` | `varchar(255)` | 是 |  | 拼音码 |
| `wb_str` | `varchar(255)` | 是 |  | 五笔码 |
| `inventory_status_enum` | `varchar(255)` | 否 |  | 库存状态（ACTIVE/INACTIVE），与 PublicationStatus 编码对齐 |
| `supplier_id` | `int8` | 否 |  | 供应商标识 |
| `description_text` | `varchar(255)` | 是 |  | 描述文本 |
| `unit_code` | `varchar(255)` | 否 |  | 计量单位编码 |
| `quantity` | `numeric(18,2)` | 否 |  | 当前库存数量 |
| `characteristic_json` | `varchar(255)` | 是 |  | 特征扩展 JSON |
| `lot_number` | `varchar(255)` | 否 |  | 产品批号 |
| `production_date` | `timestamptz(6)` | 是 |  | 生产日期 |
| `expiration_date` | `timestamptz(6)` | 是 |  | 效期 |
| `validity_mon` | `int4` | 是 |  | 有效期月数 |
| `location_store_id` | `int8` | 是 |  | 货位标识 |
| `location_id` | `int8` | 否 |  | 库房标识 |
| `trace_no` | `varchar(50000)` | 是 |  | 追溯码 |
| `packaging_levels` | `int4` | 是 |  | 追溯码包装层级 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
