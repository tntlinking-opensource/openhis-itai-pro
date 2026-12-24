# zxplat_qrtz_job_execution_log

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_qrtz_job_execution_log` |
| 域 | 调度（Quartz） |
| 说明 | ZXPlat 扩展：定时任务执行历史（非 Quartz 内置 fired_triggers 替代品） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 13 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `sched_name` | `VARCHAR(120)` | 否 | 'ZxplatScheduler' | 调度名称 |
| `job_name` | `VARCHAR(200)` | 否 |  | 任务名称 |
| `job_group` | `VARCHAR(200)` | 否 |  | 任务分组 |
| `job_bean_name` | `VARCHAR(128)` | 否 |  | 任务Bean名称 |
| `display_name` | `VARCHAR(128)` | 是 |  | 显示名称 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `execution_type` | `VARCHAR(16)` | 否 |  | 执行类型 |
| `success` | `BOOLEAN` | 否 |  | 成功 |
| `error_message` | `TEXT` | 是 |  | 错误消息 |
| `duration_ms` | `BIGINT` | 否 |  | 耗时ms |
| `started_at` | `TIMESTAMPTZ` | 否 |  | 开始时间 |
| `finished_at` | `TIMESTAMPTZ` | 否 |  | 结束时间 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
