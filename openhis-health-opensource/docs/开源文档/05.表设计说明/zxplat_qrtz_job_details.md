# zxplat_qrtz_job_details

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_qrtz_job_details` |
| 域 | 调度（Quartz） |
| 说明 | Quartz 作业详情 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 10 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `sched_name` | `VARCHAR(120)` | 否 |  | 调度器名称 |
| `job_name` | `VARCHAR(200)` | 否 |  | 作业名称 |
| `job_group` | `VARCHAR(200)` | 否 |  | 作业组 |
| `description` | `VARCHAR(250)` | 是 |  | 描述 |
| `job_class_name` | `VARCHAR(250)` | 否 |  | 作业类名 |
| `is_durable` | `BOOLEAN` | 否 |  | 是否持久化 |
| `is_nonconcurrent` | `BOOLEAN` | 否 |  | 是否禁止并发 |
| `is_update_data` | `BOOLEAN` | 否 |  | 是否更新数据 |
| `requests_recovery` | `BOOLEAN` | 否 |  | 是否请求恢复 |
| `job_data` | `BYTEA` | 是 |  | 作业数据（BLOB） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
