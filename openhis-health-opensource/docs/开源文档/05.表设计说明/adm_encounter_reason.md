# adm_encounter_reason

| 项 | 说明 |
|----|------|
| 表名 | `adm_encounter_reason` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 encounter reason |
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
| `encounter_id` | `int8` | 否 |  | 就诊原因子实体：记录就诊事由的来源表与业务主键及用途编码 |
| `use_code` | `varchar(255)` | 否 |  | 用途编码（如挂号原因类型） |
| `reason_table` | `varchar(255)` | 是 |  | 原因实体所在逻辑表名 |
| `reason_id` | `int8` | 是 |  | 原因业务主键 |
| `description` | `varchar(255)` | 是 |  | 原因描述 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
