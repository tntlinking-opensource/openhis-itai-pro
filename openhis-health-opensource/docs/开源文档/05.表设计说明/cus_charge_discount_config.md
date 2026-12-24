# cus_charge_discount_config

| 项 | 说明 |
|----|------|
| 表名 | `cus_charge_discount_config` |
| 域 | 自定义（CUS） |
| 说明 | 收费折扣配置：命名套餐 + 四种方案 + 三大目录大类/单项；仅 ACTIVE 参与使用；编辑=停用后新增 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `bus_no` | `varchar(64)` | 否 |  | 折扣套餐业务编号：`CDC`+8 位序号（如 CDC00000001）；同套餐多行共用；列表「编号」 |
| `package_name` | `varchar(128)` | 否 |  | 折扣套餐名称；同套餐多行共用 |
| `scheme_enum` | `varchar(64)` | 否 |  | FIXED_RATE / FREE_RATE / FIXED_AMOUNT / FREE_AMOUNT |
| `product_table` | `varchar(255)` | 否 |  | 三大目录表名：med_medication_definition / wkf_activity_definition / adm_device_definition |
| `category_code` | `varchar(255)` | 是 |  | 大类行必填；单项行必须空；码表随 product_table |
| `product_id` | `int8` | 是 |  | 单项行必填；大类行必须空 |
| `discount_rate` | `numeric(8, 4)` | 是 |  | 仅 FIXED_RATE 必填 (0,1]；其余方案必须空 |
| `discount_amount` | `numeric(18, 2)` | 是 |  | 仅 FIXED_AMOUNT 必填且 >0；其余方案必须空 |
| `status_enum` | `varchar(64)` | 否 |  | ACTIVE / INACTIVE；仅 ACTIVE 参与使用与能力门控 |
| `remark` | `varchar(512)` | 是 |  | 配置说明 |
| `org_id` | `int8` | 是 |  | 预留院区；首版可空=租户全院 |

## 备注

- 字段来自当前仓库 Flyway DDL（含 `V21__cus_charge_discount_config_package_scheme.sql`）。
- 唯一键：同套餐 + 大类/单项，**仅 ACTIVE 未删**行占位，以支持「编辑=停用后新增」。
- 同套餐下全部 ACTIVE 行的 `scheme_enum` 必须一致。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
