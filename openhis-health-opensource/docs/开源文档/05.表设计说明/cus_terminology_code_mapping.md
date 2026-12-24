# cus_terminology_code_mapping

| 项 | 说明 |
|----|------|
| 表名 | `cus_terminology_code_mapping` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 terminology code mapping |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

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
| `source_item_table` | `varchar(255)` | 否 |  | 来源项table |
| `source_item_no` | `varchar(255)` | 否 |  | 来源项编号 |
| `target_item_no` | `varchar(255)` | 否 |  | target项编号 |
| `target_name` | `varchar(255)` | 是 |  | target名称 |
| `active_flag` | `bool` | 否 |  | 是否启用 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
