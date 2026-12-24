# doc_inventory_item_snapshot

| 项 | 说明 |
|----|------|
| 表名 | `doc_inventory_item_snapshot` |
| 域 | 单据快照 |
| 说明 | 库存明细快照静表（DM-DOC-001） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 43 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 否 |  | 租户标识 |
| `bus_no` | `varchar(32)` | 否 |  | 批次单号（ABU+yyyyMMdd+2位序号） |
| `snapshot_time` | `timestamptz(6)` | 否 |  | 快照时刻 |
| `inventory_item_id` | `int8` | 否 |  | 源库存项标识（写入时刻 wkf_inventory_item.id） |
| `item_table` | `varchar(64)` | 否 |  | 物品定义表名 |
| `item_id` | `int8` | 否 |  | 物品定义标识 |
| `charge_item_definition_id` | `int8` | 是 |  | 收费项定义标识 |
| `warehouse_id` | `int8` | 否 |  | 库房标识（不含货位） |
| `supplier_id` | `int8` | 否 |  | 供应商标识 |
| `product_bus_no` | `varchar(64)` | 是 |  | 项目编码 |
| `name` | `varchar(255)` | 否 |  | 项目名称 |
| `merchandise_name` | `varchar(255)` | 是 |  | 商品名称 |
| `total_volume` | `varchar(255)` | 是 |  | 规格 |
| `manufacturer` | `varchar(255)` | 是 |  | 厂家/产地 |
| `approval_number` | `varchar(128)` | 是 |  | 批准文号 |
| `yb_no` | `varchar(64)` | 是 |  | 医保码 |
| `trace_no` | `varchar(50000)` | 是 |  | 追溯码 |
| `py_str` | `varchar(255)` | 是 |  | 拼音码（备份关键字/排序） |
| `wb_str` | `varchar(255)` | 是 |  | 五笔码（备份关键字） |
| `lot_number` | `varchar(255)` | 否 |  | 生产批号 |
| `quantity` | `numeric(18, 2)` | 否 |  | 账面数量（拆零最小单位） |
| `package_unit_ratio` | `numeric(18, 4)` | 是 |  | 拆零↔包装倍数（1包装=ratio拆零） |
| `package_unit_code` | `varchar(64)` | 是 |  | 包装单位编码 |
| `lot_number_cost_amount` | `numeric(18, 4)` | 是 |  | 批号进价（包装整包） |
| `lot_number_price_amount` | `numeric(18, 4)` | 是 |  | 批号售价（包装整包） |
| `line_cost_total` | `numeric(18, 4)` | 是 |  | 进价行总额（写入时刻冻结） |
| `line_price_total` | `numeric(18, 4)` | 是 |  | 售价行总额（写入时刻冻结） |
| `production_date` | `timestamptz(6)` | 是 |  | 生产日期 |
| `expiration_date` | `timestamptz(6)` | 是 |  | 效期 |
| `remaining_days` | `int4` | 是 |  | 剩余过期天数（写入时刻冻结） |
| `inventory_status_enum` | `varchar(32)` | 否 |  | 供应状态（PublicationStatus code） |
| `chrgitm_lv` | `int4` | 是 |  | 医保等级码 |
| `medication_category_code` | `varchar(64)` | 是 |  | 药品分类编码 |
| `device_category_code` | `varchar(64)` | 是 |  | 耗材分类编码 |
| `dose_form_code` | `varchar(64)` | 是 |  | 剂型编码 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
