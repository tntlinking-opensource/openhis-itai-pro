# zxplat_qrtz_fired_triggers

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_qrtz_fired_triggers` |
| 域 | 调度（Quartz） |
| 说明 | Quartz 已触发记录 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 13 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `sched_name` | `VARCHAR(120)` | 否 |  | 调度器名称 |
| `entry_id` | `VARCHAR(95)` | 否 |  | 条目 ID |
| `trigger_name` | `VARCHAR(200)` | 否 |  | 触发器名称 |
| `trigger_group` | `VARCHAR(200)` | 否 |  | 触发器组 |
| `instance_name` | `VARCHAR(200)` | 否 |  | 实例名称 |
| `fired_time` | `BIGINT` | 否 |  | 触发时间（毫秒） |
| `sched_time` | `BIGINT` | 否 |  | 计划时间（毫秒） |
| `priority` | `INTEGER` | 否 |  | 优先级 |
| `state` | `VARCHAR(16)` | 否 |  | 状态 |
| `job_name` | `VARCHAR(200)` | 是 |  | 作业名称 |
| `job_group` | `VARCHAR(200)` | 是 |  | 作业组 |
| `is_nonconcurrent` | `BOOLEAN` | 是 |  | 是否禁止并发 |
| `requests_recovery` | `BOOLEAN` | 是 |  | 是否请求恢复 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
