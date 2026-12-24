# zxplat_qrtz_scheduler_state

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_qrtz_scheduler_state` |
| 域 | 调度（Quartz） |
| 说明 | Quartz 调度器状态 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 4 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `sched_name` | `VARCHAR(120)` | 否 |  | 调度器名称 |
| `instance_name` | `VARCHAR(200)` | 否 |  | 实例名称 |
| `last_checkin_time` | `BIGINT` | 否 |  | 最后检入时间（毫秒） |
| `checkin_interval` | `BIGINT` | 否 |  | 检入间隔（毫秒） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
