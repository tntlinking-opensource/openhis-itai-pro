# med_medication_definition

| 项 | 说明 |
|----|------|
| 表名 | `med_medication_definition` |
| 域 | 药品（MED） |
| 说明 | 药品 medication definition |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 85 |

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
| `bus_no` | `varchar(255)` | 否 |  | 药品定义聚合根 |
| `name` | `varchar(255)` | 否 |  | 药品名称 |
| `domain_enum` | `varchar(255)` | 是 |  | 适用范围编码 |
| `med_version` | `varchar(255)` | 是 |  | 药品版本 |
| `name_en` | `varchar(255)` | 是 |  | 英文药名 |
| `py_str` | `varchar(255)` | 是 |  | 药品名称拼音码 |
| `wb_str` | `varchar(255)` | 是 |  | 药品名称五笔码 |
| `category_code` | `varchar(255)` | 是 |  | 药品分类编码 |
| `merchandise_name` | `varchar(255)` | 是 |  | 商品名称 |
| `merchandise_py_str` | `varchar(255)` | 是 |  | 商品名拼音码 |
| `merchandise_wb_str` | `varchar(255)` | 是 |  | 商品名五笔码 |
| `purchase_unit_code` | `varchar(255)` | 是 |  | 采购单位（5类单位之一） |
| `split_unit_code` | `varchar(255)` | 是 |  | 拆零单位（5类单位之一） |
| `comprised_text` | `varchar(255)` | 是 |  | 所含耗材描述 |
| `ingredient` | `varchar(255)` | 是 |  | 成分 |
| `dose_from` | `int4` | 是 |  | 剂量形式编码 |
| `approval_number` | `varchar(255)` | 是 |  | 批准文号 |
| `yb_match_flag` | `bool` | 是 |  | 医保是否已对码 |
| `yb_no` | `varchar(255)` | 是 |  | 医保编码 |
| `pharmacology_category_code` | `varchar(255)` | 是 |  | 药理作用分类编码 |
| `skin_test_flag` | `bool` | 是 |  | 是否皮试药 |
| `inject_flag` | `bool` | 是 |  | 是否注射药物 |
| `manufacturer_id` | `int8` | 是 |  | 生产厂家标识（cus_supplier.id，type=生产厂家） |
| `supply_id` | `int8` | 是 |  | 供应商标识 |
| `restricted_flag` | `bool` | 是 |  | 是否限制使用 |
| `restricted_scope` | `text` | 是 |  | 限制使用范围 |
| `active_flag` | `bool` | 是 |  | 启用标记（true=启用，false=停用） |
| `children_flag` | `bool` | 是 |  | 儿童用药标志 |
| `characteristic` | `int4` | 是 |  | 产品特性编码 |
| `item_min_quantity` | `numeric(18,2)` | 是 |  | 最小库存警戒数量 |
| `item_max_quantity` | `numeric(18,2)` | 是 |  | 最大库存警戒数量 |
| `def_encounter_unit_code` | `varchar(255)` | 是 |  | 默认门诊单位编码 |
| `def_inhospital_unit_code` | `varchar(255)` | 是 |  | 默认住院单位编码 |
| `national_drug_code` | `varchar(255)` | 是 |  | 国家药品贯标编码 |
| `part_attribute_enum` | `varchar(255)` | 是 |  | 拆分属性编码 |
| `antibiotic_code` | `varchar(255)` | 是 |  | 抗生素分类编码 |
| `restricted_enum` | `varchar(255)` | 是 |  | 权限限制枚举编码 |
| `self_flag` | `bool` | 是 |  | 是否自制 |
| `antibiotic_flag` | `bool` | 是 |  | 是否抗生素 |
| `basic_flag` | `bool` | 是 |  | 是否基药 |
| `national_monitor_flag` | `bool` | 是 |  | 是否国家重点监控药品 |
| `central_purchase_flag` | `bool` | 是 |  | 是否集采药品 |
| `one_retreat_two_anti_flag` | `bool` | 是 |  | 是否一退两抗 |
| `tho_part_attribute_enum` | `varchar(255)` | 是 |  | 住院临时医嘱拆分属性编码 |
| `chrgitm_lv` | `int4` | 是 |  | 医保等级 |
| `mr_settlement_type_code` | `varchar(255)` | 是 |  | 病案结算类型（术语 mr_settlement_type_code） |
| `rx_flag` | `bool` | 是 |  | 处方药标志 |
| `dosage_instruction` | `varchar(255)` | 是 |  | 用药说明 |
| `drug69_code` | `varchar(255)` | 是 |  | 药品 69 码 |
| `total_volume` | `varchar(255)` | 是 |  | 规格 |
| `dose_form_code` | `varchar(255)` | 是 |  | 剂型编码 |
| `dose_unit_code` | `varchar(255)` | 是 |  | 剂量单位（5类单位之一） |
| `package_unit_code` | `varchar(255)` | 是 |  | 销售单位（5类单位之一） |
| `stock_unit_code` | `varchar(255)` | 是 |  | 库存单位（5类单位之一） |
| `method_code` | `varchar(255)` | 是 |  | 默认用法编码 |
| `rate_code` | `varchar(255)` | 是 |  | 默认频次编码 |
| `dose` | `numeric(18,6)` | 是 |  | 单次剂量 |
| `min_unit` | `numeric(18,2)` | 是 |  | 单次最小剂量 |
| `max_unit` | `numeric(18,2)` | 是 |  | 单次最大剂量 |
| `usage_limit` | `numeric(18,2)` | 是 |  | 用量限定 |
| `location_id` | `int8` | 是 |  | 采购入库位置（他域事实列） |
| `status_enum` | `varchar(255)` | 否 |  | 生命周期状态编码（DRAFT/ACTIVE/INACTIVE/DISCARDED） |
| `org_id` | `int8` | 否 |  | 机构标识 |
| `ingredient_item` | `varchar(255)` | 是 |  | 成分项 |
| `definition` | `text` | 是 |  | 药品说明 |
| `ddd_code` | `varchar(255)` | 是 |  | DDD（日限定剂量）编码 |
| `ddd_unit_code` | `varchar(255)` | 是 |  | DDD（日限定剂量）单位编码 |
| `min_rate_code` | `varchar(255)` | 是 |  | 最小频次编码 |
| `max_rate_code` | `varchar(255)` | 是 |  | 最大频次编码 |
| `dose_unit_ratio` | `numeric(18,6)` | 是 |  | 剂量单位→拆零单位换算倍数（拆零单位为1） |
| `purchase_unit_ratio` | `numeric(18,6)` | 是 |  | 采购单位→拆零单位换算倍数（拆零单位为1） |
| `stock_unit_ratio` | `numeric(18,6)` | 是 |  | 库存单位→拆零单位换算倍数（拆零单位为1） |
| `package_unit_ratio` | `numeric(18,6)` | 是 |  | 销售单位→拆零单位换算倍数（拆零单位为1） |
| `trace_unit_code` | `varchar(64)` | 是 |  | 追溯码所贴包装单位（可游离于采购/包装/库存/拆零/剂量五类之外） |
| `trace_unit_ratio` | `numeric(18,6)` | 是 |  | 1 个追溯码单位对应的拆零数量；须 > 0 |
| `surplus_retention_batch_code` | `varchar(255)` | 是 |  | 结余留用批次号（术语 surplus_retention_batch_code；可选） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
