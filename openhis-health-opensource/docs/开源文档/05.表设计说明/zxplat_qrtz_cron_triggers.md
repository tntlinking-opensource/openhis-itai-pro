# zxplat_qrtz_cron_triggers

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_qrtz_cron_triggers` |
| 域 | 调度（Quartz） |
| 说明 | Quartz Cron 触发器 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 5 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `sched_name` | `VARCHAR(120)` | 否 |  | 调度器名称 |
| `trigger_name` | `VARCHAR(200)` | 否 |  | 触发器名称 |
| `trigger_group` | `VARCHAR(200)` | 否 |  | 触发器组 |
| `cron_expression` | `VARCHAR(120)` | 否 |  | Cron 表达式 |
| `time_zone_id` | `VARCHAR(80)` | 是 |  | 时区 ID |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
