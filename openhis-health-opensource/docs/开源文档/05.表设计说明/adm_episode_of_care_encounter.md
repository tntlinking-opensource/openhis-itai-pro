# adm_episode_of_care_encounter

| 项 | 说明 |
|----|------|
| 表名 | `adm_episode_of_care_encounter` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 episode of care encounter |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 14 |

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
| `episode_of_care_id` | `int8` | 否 |  | 疗程-就诊关联实体：记录某次就诊加入/离开疗程的时间 |
| `encounter_id` | `int8` | 否 |  | 就诊主键 |
| `join_time` | `timestamptz(6)` | 否 |  | 纳入疗程时间 |
| `leave_time` | `timestamptz(6)` | 是 |  | 离开疗程时间（未离开时为空） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
