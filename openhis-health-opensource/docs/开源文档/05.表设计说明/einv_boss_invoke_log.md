# einv_boss_invoke_log

| 项 | 说明 |
|----|------|
| 表名 | `einv_boss_invoke_log` |
| 域 | 电子票据 |
| 说明 | einvBossinvoke日志 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 10 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `task_id` | `BIGINT` | 是 |  | task标识 |
| `service_id` | `VARCHAR(50)` | 否 |  | 服务标识 |
| `bus_no` | `VARCHAR(50)` | 是 |  | 业务编号 |
| `result_code` | `VARCHAR(20)` | 是 |  | result编码 |
| `duration_ms` | `INT` | 是 |  | 耗时ms |
| `request_digest` | `VARCHAR(500)` | 是 |  | 申请digest |
| `response_digest` | `VARCHAR(500)` | 是 |  | 响应摘要 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
