# cus_service_device_template

| 项 | 说明 |
|----|------|
| 表名 | `cus_service_device_template` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 service device template |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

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
| `range_code` | `varchar(255)` | 否 |  | 诊疗耗材绑定聚合根 |
| `type_code` | `varchar(255)` | 否 |  | 绑定类型编码（1 用法/2 诊疗/3 号源） |
| `item_table` | `varchar(255)` | 否 |  | 来源表名 |
| `item_id` | `varchar(255)` | 否 |  | 来源项标识（跨表主键类型不一，持久化为 String） |
| `dev_act_table` | `varchar(255)` | 否 |  | 目标表名（诊疗定义表或耗材定义表） |
| `dev_act_id` | `int8` | 否 |  | 目标项标识（诊疗或耗材定义主键） |
| `quantity` | `numeric(18,2)` | 否 |  | 绑定数量（> 0） |
| `unit_code` | `varchar(255)` | 否 |  | 单位编码 |
| `status_enum` | `varchar(255)` | 否 |  | 发布状态（active/retired） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
