# cus_charge_item_auto_gen

| 项 | 说明 |
|----|------|
| 表名 | `cus_charge_item_auto_gen` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 charge item auto gen |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 22 |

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
| `rule_name` | `varchar(255)` | 否 |  | 收费明细自动生成规则聚合根 |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举（发布状态） |
| `trigger_source_table` | `varchar(255)` | 否 |  | 触发来源表名（落库字符串须与来源聚合主表表名一致） |
| `trigger_source_id` | `int8` | 否 |  | 触发来源主键 |
| `charge_definition_id` | `int8` | 否 |  | 收费项定价标识（adm_charge_item_definition.id） |
| `performing_org_id` | `int8` | 是 |  | 执行科室标识（为空表示全局规则） |
| `quantity_value` | `numeric(18,2)` | 否 |  | 默认数量（大于 0） |
| `priority` | `int4` | 否 |  | 优先级（数值越小越靠前） |
| `remark` | `varchar(255)` | 是 |  | 备注 |
| `encounter_id` | `int8` | 否 |  | 住院就诊标识（adm_encounter.id） |
| `business_time` | `time(6)` | 否 | TIME '23:59:59' | 滚费业务时刻（billDate 当日；默认 23:59:59；护理分支不读本列） |
| `billing_practitioner_id` | `int8` | 是 |  | 滚费计费人（adm_practitioner.id；写入 Charge.performer_id / Procedure 主执行人） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
