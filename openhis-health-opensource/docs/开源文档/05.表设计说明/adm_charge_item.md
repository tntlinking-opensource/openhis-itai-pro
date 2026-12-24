# adm_charge_item

| 项 | 说明 |
|----|------|
| 表名 | `adm_charge_item` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 charge item |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 55 |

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
| `generate_source_enum` | `varchar(255)` | 是 |  | 生成来源存储码（DM generate_source_enum） |
| `context_enum` | `varchar(255)` | 是 |  | 收费上下文存储码（DM context_enum） |
| `bus_no` | `varchar(255)` | 是 |  | 业务流水号（DM bus_no） |
| `parent_id` | `int8` | 是 |  | 父收费明细主键（拆分/关联场景，DM parent_id） |
| `prescription_no` | `varchar(255)` | 是 |  | 处方号展示/追溯（DM prescription_no） |
| `patient_id` | `int8` | 否 |  | 患者主键（DM patient_id） |
| `encounter_id` | `int8` | 否 |  | 就诊主键（DM encounter_id） |
| `service_table` | `varchar(255)` | 是 |  | 上游业务表名锚点（BR-CHG-001，DM service_table） |
| `service_id` | `int8` | 是 |  | 上游业务主键锚点（DM service_id） |
| `account_id` | `int8` | 是 |  | 账户主键（DM account_id） |
| `definition_id` | `int8` | 是 |  | 收费项目定义主键（DM definition_id） |
| `status_enum` | `varchar(255)` | 是 |  | 收费明细聚合根（DM-ADM-011 §3.1，表 adm_charge_item） |
| `total_price` | `numeric(19,6)` | 是 |  | 总价（DM total_price） |
| `occurrence_time` | `timestamptz(6)` | 是 |  | 费用发生时刻（DM occurrence_time） |
| `fee_confirmer_id` | `int8` | 是 |  | 医技确费人主键（DM fee_confirmer_id；空=未确费） |
| `fee_confirmed_at` | `timestamptz(6)` | 是 |  | 医技确费时刻（DM fee_confirmed_at） |
| `requesting_org_id` | `int8` | 是 |  | 申请机构主键（DM requesting_org_id） |
| `cost_org_id` | `int8` | 是 |  | 成本归属机构主键（DM cost_org_id） |
| `quantity_value` | `numeric(18, 4)` | 是 |  | 数量值（DM quantity_value） |
| `quantity_unit` | `varchar(255)` | 是 |  | 数量单位（DM quantity_unit） |
| `unit_price` | `numeric(19, 6)` | 是 |  | 单价（DM unit_price） |
| `def_detail_id` | `int8` | 是 |  | 定义明细主键（DM def_detail_id） |
| `base_amount` | `numeric(19, 6)` | 是 |  | 基准金额（DM base_amount） |
| `discount_amount` | `numeric(19, 6)` | 是 |  | 折扣金额（DM discount_amount） |
| `surcharge_amount` | `numeric(19, 6)` | 是 |  | 附加费金额（DM surcharge_amount） |
| `system_discount_price` | `numeric(19, 6)` | 是 |  | 系统折后价（DM system_discount_price） |
| `manual_adjusted_price` | `numeric(19, 6)` | 是 |  | 手工调价后金额（DM manual_adjusted_price） |
| `override_reason_code` | `varchar(255)` | 是 |  | 改价原因码（DM override_reason_code） |
| `override_reason_text` | `varchar(255)` | 是 |  | 改价原因说明（DM override_reason_text） |
| `enterer_id` | `int8` | 是 |  | 录入人主键（DM enterer_id） |
| `entered_date` | `timestamptz(6)` | 是 |  | 录入时间（DM entered_date） |
| `product_table` | `varchar(255)` | 是 |  | 产品来源表名（DM product_table） |
| `product_id` | `int8` | 是 |  | 产品主键（DM product_id） |
| `procedure_id` | `int8` | 是 |  | 处置/手术类关联主键（DM procedure_id） |
| `dispense_table` | `varchar(255)` | 是 |  | 发药来源表名（DM dispense_table） |
| `dispense_id` | `int8` | 是 |  | 发药主键（DM dispense_id） |
| `claim_state_enum` | `int4` | 是 |  | 理赔状态枚举（DM claim_state_enum） |
| `print_count` | `int4` | 是 |  | 打印次数（DM print_count） |
| `org_id` | `int8` | 是 |  | 开立机构主键（DM org_id） |
| `refund_id` | `int8` | 是 |  | 退费关联主键（DM refund_id） |
| `encounter_diagnosis_ids` | `varchar(2000)` | 是 |  | 绑定就诊诊断主键 CSV（有序，首位为主诊断 adm_encounter_diagnosis.id；挂费自请求拷贝） |
| `tcm_flag` | `bool` | 是 |  | 是否中医相关标记（DM tcm_flag） |
| `settle_discount_rate` | `numeric(8, 4)` | 是 |  | 结算折扣率快照：折后占原价 (0,1]；折率路径有值；金额/抹零路径必须空 |
| `settle_discount_source_enum` | `varchar(32)` | 是 |  | 结算折扣来源：NONE/CONFIG/CASHIER/AMOUNT；AMOUNT=整单金额优惠参与行 |
| `settle_discount_package_bus_no` | `varchar(32)` | 是 |  | 结算命中套餐 bus_no；空=本行未参与；见 health V26 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
