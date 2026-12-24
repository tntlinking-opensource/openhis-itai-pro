# prt_template

| 项 | 说明 |
|----|------|
| 表名 | `prt_template` |
| 域 | 打印（PRT） |
| 说明 | 画布打印模板 PrintTemplate |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 否 |  | 租户标识 |
| `organization_id` | `int8` | 是 |  | 机构标识 |
| `bus_no` | `varchar(64)` | 否 |  | 业务编号 |
| `name` | `varchar(128)` | 否 |  | 名称 |
| `status` | `varchar(16)` | 否 |  | 状态 |
| `version` | `int4` | 否 |  | 乐观锁版本号 |
| `print_json` | `jsonb` | 否 |  | 打印JSON |
| `schema_version` | `int4` | 否 | 1 | 结构版本 |
| `sample_print_data` | `jsonb` | 是 |  | sample打印data |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `scenario_code` | `varchar(64)` | 是 |  | 业务场景码（如 op-rx-print）；published 行用于 preparePrint 按场景解析 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
