# cus_order_template_line

| 项 | 说明 |
|----|------|
| 表名 | `cus_order_template_line` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 order template line |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 27 |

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
| `order_template_id` | `int8` | 否 |  | order模板标识 |
| `line_kind_enum` | `varchar(255)` | 否 |  | linekind枚举值 |
| `medication_definition_id` | `int8` | 是 |  | 药品定义标识 |
| `activity_definition_id` | `int8` | 是 |  | 活动定义标识 |
| `device_definition_id` | `int8` | 是 |  | 设备定义标识 |
| `group_key` | `varchar(255)` | 是 |  | 分组key |
| `sort_order` | `int4` | 否 |  | 排序号 |
| `default_quantity` | `numeric(18,2)` | 是 |  | default数量 |
| `default_unit_code` | `varchar(255)` | 是 |  | default单元编码 |
| `default_days` | `int4` | 是 |  | 默认天数 |
| `frequency_id` | `int8` | 是 |  | 频次标识 |
| `route_code` | `varchar(255)` | 是 |  | route编码 |
| `dosage_text` | `varchar(255)` | 是 |  | dosage文本 |
| `default_perform_org_id` | `int8` | 是 |  | defaultperformorg标识 |
| `line_remark` | `varchar(255)` | 是 |  | 行备注 |
| `chinese_herbs_dose_quantity` | `numeric(18, 2)` | 是 |  | 组套模板行（聚合内子实体） |
| `suffering_flag` | `bool` | 是 |  | TCM 行级代煎标志 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
