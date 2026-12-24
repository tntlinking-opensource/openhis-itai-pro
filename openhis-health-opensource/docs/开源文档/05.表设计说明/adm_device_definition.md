# adm_device_definition

| 项 | 说明 |
|----|------|
| 表名 | `adm_device_definition` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 device definition |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 57 |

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
| `name` | `varchar(255)` | 否 |  | 器材定义聚合根（DM-ADM-008 §3.1，SDD §4.2） |
| `bus_no` | `varchar(255)` | 是 |  | 器材业务编码（院内唯一） |
| `py_str` | `varchar(255)` | 是 |  | 拼音码（用于检索） |
| `wb_str` | `varchar(255)` | 是 |  | 五笔码（用于检索） |
| `category_code` | `varchar(255)` | 是 |  | 器材分类编码 |
| `type_code` | `varchar(255)` | 是 |  | 器材种类编码 |
| `purchase_unit_code` | `varchar(255)` | 是 |  | 采购单位（5类单位之一） |
| `total_volume` | `varchar(255)` | 是 |  | 包装规格描述（与药品 total_volume 语义对齐） |
| `item_min_quantity` | `numeric(18,2)` | 是 |  | 最小库存警戒量 |
| `item_max_quantity` | `numeric(18,2)` | 是 |  | 最大库存警戒量 |
| `split_unit_code` | `varchar(255)` | 是 |  | 拆零单位（5类单位之一） |
| `merchandise_name` | `varchar(255)` | 是 |  | 商品名称 |
| `merchandise_py_str` | `varchar(255)` | 是 |  | 商品名拼音检索码 |
| `merchandise_wb_str` | `varchar(255)` | 是 |  | 商品名五笔检索码 |
| `def_encounter_unit_code` | `varchar(255)` | 是 |  | 默认门诊/就诊单位编码 |
| `def_inhospital_unit_code` | `varchar(255)` | 是 |  | 默认住院单位编码 |
| `org_id` | `int8` | 是 |  | 所属科室标识 |
| `location_id` | `int8` | 是 |  | 所在位置标识 |
| `model_number` | `varchar(255)` | 是 |  | 产品型号 |
| `hvcm_flag` | `bool` | 是 |  | 高值器材标志 |
| `chargeable_flag` | `bool` | 是 |  | 是否为收费耗材标记 |
| `mr_settlement_type_code` | `varchar(255)` | 是 |  | 病案结算类型（术语 mr_settlement_type_code） |
| `dose_unit_code` | `varchar(255)` | 是 |  | 剂量单位（5类单位之一） |
| `package_unit_code` | `varchar(255)` | 是 |  | 销售单位（5类单位之一） |
| `stock_unit_code` | `varchar(255)` | 是 |  | 库存单位（5类单位之一） |
| `approval_number` | `varchar(255)` | 是 |  | 批准文号 |
| `manufacturer_id` | `int8` | 是 |  | 生产厂家标识（cus_supplier.id，type=生产厂家） |
| `supply_id` | `int8` | 是 |  | 供应商标识 |
| `description` | `varchar(255)` | 是 |  | 器材说明 |
| `jurisdiction` | `varchar(255)` | 是 |  | 适用范围描述 |
| `device_version` | `varchar(255)` | 是 |  | 器材版本 |
| `substance_text` | `varchar(255)` | 是 |  | 主要成分描述 |
| `allergen_flag` | `bool` | 是 |  | 过敏标记 |
| `rx_flag` | `bool` | 是 |  | 处方标志 |
| `yb_flag` | `bool` | 是 |  | 医保标记 |
| `yb_no` | `varchar(255)` | 是 |  | 医保编码 |
| `yb_match_flag` | `bool` | 是 |  | 医保对码标记 |
| `chrgitm_lv` | `int4` | 是 |  | 医保等级 |
| `status_enum` | `varchar(255)` | 否 |  | 发布状态（存储为整数码） |
| `active_flag` | `bool` | 否 |  | 是否启用标记 |
| `yb_mapping_code` | `varchar(255)` | 是 |  | 医保对码标识 |
| `dose_unit_ratio` | `numeric(18,6)` | 是 |  | 剂量单位→拆零单位换算倍数（拆零单位为1） |
| `purchase_unit_ratio` | `numeric(18,6)` | 是 |  | 采购单位→拆零单位换算倍数（拆零单位为1） |
| `stock_unit_ratio` | `numeric(18,6)` | 是 |  | 库存单位→拆零单位换算倍数（拆零单位为1） |
| `package_unit_ratio` | `numeric(18,6)` | 是 |  | 销售单位→拆零单位换算倍数（拆零单位为1） |
| `trace_unit_code` | `varchar(64)` | 是 |  | 追溯码所贴包装单位（可空；有码时须与 ratio 同时维护） |
| `trace_unit_ratio` | `numeric(18,6)` | 是 |  | 1 个追溯码单位对应的拆零数量；可空；有码时须 > 0 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
