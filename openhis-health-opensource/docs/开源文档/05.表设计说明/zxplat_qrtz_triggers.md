# zxplat_qrtz_triggers

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_qrtz_triggers` |
| 域 | 调度（Quartz） |
| 说明 | Quartz 触发器 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `sched_name` | `VARCHAR(120)` | 否 |  | 调度器名称 |
| `trigger_name` | `VARCHAR(200)` | 否 |  | 触发器名称 |
| `trigger_group` | `VARCHAR(200)` | 否 |  | 触发器组 |
| `job_name` | `VARCHAR(200)` | 否 |  | 关联作业名称 |
| `job_group` | `VARCHAR(200)` | 否 |  | 关联作业组 |
| `description` | `VARCHAR(250)` | 是 |  | 描述 |
| `next_fire_time` | `BIGINT` | 是 |  | 下次触发时间（毫秒） |
| `prev_fire_time` | `BIGINT` | 是 |  | 上次触发时间（毫秒） |
| `priority` | `INTEGER` | 是 |  | 优先级 |
| `trigger_state` | `VARCHAR(16)` | 否 |  | 触发器状态 |
| `trigger_type` | `VARCHAR(8)` | 否 |  | 触发器类型 |
| `start_time` | `BIGINT` | 否 |  | 开始时间（毫秒） |
| `end_time` | `BIGINT` | 是 |  | 结束时间（毫秒） |
| `calendar_name` | `VARCHAR(200)` | 是 |  | 日历名称 |
| `misfire_instr` | `SMALLINT` | 是 |  | 错失触发策略 |
| `job_data` | `BYTEA` | 是 |  | 触发器数据（BLOB） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
