# adm_charge_item_definition

| 项 | 说明 |
|----|------|
| 表名 | `adm_charge_item_definition` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 charge item definition |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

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
| `instance_table` | `varchar(255)` | 是 |  | 收费项目定义实体：描述某业务实例在特定价类/批次下的可计费项与价格 |
| `instance_id` | `int8` | 否 |  | 业务实例主键 |
| `charge_name` | `varchar(255)` | 是 |  | 收费展示名称 |
| `status_enum` | `varchar(255)` | 否 | 'ACTIVE' | 状态枚举编码（PublicationStatus，默认 ACTIVE） |
| `org_id` | `int8` | 是 |  | 所属机构主键（可空表示全局） |
| `type_code` | `varchar(255)` | 否 |  | 收费类型编码（fin_type_code，必填；号源落诊察费 1012） |
| `yb_type` | `varchar(255)` | 是 |  | 医保类别或对照编码 |
| `price_type_code` | `varchar(255)` | 否 |  | 价格类型编码（必填） |
| `lot_no` | `varchar(255)` | 是 |  | 批次或效期批次号 |
| `price_value` | `numeric(19,6)` | 否 |  | 价格数值（元，与 { adm_charge_item} 金额列同口径） |
| `priority` | `int4` | 是 |  | 同实例多价时的优先级（数值越小越优先，由产品约定） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
