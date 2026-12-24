# cus_frequency

| 项 | 说明 |
|----|------|
| 表名 | `cus_frequency` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 frequency |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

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
| `rate_code` | `varchar(255)` | 是 |  | 频次聚合根实体 |
| `name` | `varchar(255)` | 否 |  | 频次名称 |
| `cycle_type` | `varchar(32)` | 否 |  | 周期类型（FrequencyCycleType） |
| `day_count` | `int4` | 是 |  | 日计数 |
| `day_interval` | `int4` | 是 |  | 日间隔 |
| `day_times` | `varchar(255)` | 是 |  | 日执行时点串 |
| `week_cycle_flag` | `bool` | 是 |  | 周周期标记 |
| `total_execution_count` | `int4` | 是 |  | 总执行次数 |
| `execution_period` | `int4` | 是 |  | 执行周期 |
| `execution_period_unit` | `varchar(255)` | 是 |  | 执行周期单位 |
| `applicable_scenes` | `varchar(255)` | 是 |  | 适用场景 |
| `allow_cross_day` | `varchar(32)` | 是 |  | 允许跨日（FrequencyAllowCrossDay） |
| `active_flag` | `bool` | 否 |  | 启用标记 |
| `sort_no` | `int4` | 是 |  | 排序号 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
