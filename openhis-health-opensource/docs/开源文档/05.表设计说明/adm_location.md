# adm_location

| 项 | 说明 |
|----|------|
| 表名 | `adm_location` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 location |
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
| `name` | `varchar(255)` | 否 |  | 位置聚合根实体 |
| `bus_no` | `varchar(255)` | 否 |  | bus 编号 |
| `status_enum` | `varchar(255)` | 否 |  | status 枚举值 |
| `operational_enum` | `varchar(255)` | 是 |  | operational 枚举值 |
| `form_enum` | `varchar(255)` | 否 |  | form 枚举值 |
| `mode_enum` | `varchar(255)` | 否 |  | mode 枚举值 |
| `type_json` | `varchar(255)` | 是 |  | type JSON 快照 |
| `organization_id` | `int8` | 否 |  | organization 标识 |
| `display_order` | `int4` | 是 |  | 显示顺序 |
| `py_str` | `varchar(255)` | 是 |  | 拼音码 |
| `wb_str` | `varchar(255)` | 是 |  | 五笔码 |
| `parent_id` | `int8` | 是 |  | parent 标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
