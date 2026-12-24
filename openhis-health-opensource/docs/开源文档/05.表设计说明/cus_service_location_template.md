# cus_service_location_template

| 项 | 说明 |
|----|------|
| 表名 | `cus_service_location_template` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 service location template |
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
| `organization_id` | `int8` | 否 |  | 机构标识 |
| `item_table` | `varchar(255)` | 否 |  | 项table |
| `distribution_category_code` | `varchar(255)` | 否 |  | distributioncategory编码 |
| `def_location_id` | `int8` | 否 |  | def位置标识 |
| `item_definition_id` | `int8` | 是 |  | 项定义标识 |
| `type_code` | `varchar(64)` | 是 |  | 耗材种类编码（术语 device_type_code）；空表示通配；药品行通常为空 |
| `method_code` | `varchar(255)` | 是 |  | method编码 |
| `start_time` | `time(6)` | 是 |  | 开始时间 |
| `end_time` | `time(6)` | 是 |  | 结束时间 |
| `priority` | `int4` | 否 |  | 优先级 |
| `display_order` | `int4` | 是 |  | 显示顺序 |
| `remark` | `varchar(255)` | 是 |  | 备注 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
