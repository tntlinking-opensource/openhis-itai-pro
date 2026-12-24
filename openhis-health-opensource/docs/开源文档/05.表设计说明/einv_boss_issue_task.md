# einv_boss_issue_task

| 项 | 说明 |
|----|------|
| 表名 | `einv_boss_issue_task` |
| 域 | 电子票据 |
| 说明 | einv_boss_issue_task |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `invoice_id` | `BIGINT` | 否 |  | 发票标识 |
| `document_id` | `BIGINT` | 否 |  | 文档标识 |
| `status` | `VARCHAR(20)` | 否 |  | 状态 |
| `attempt_count` | `INT` | 否 | 0 | 尝试次数 |
| `next_retry_at` | `TIMESTAMP` | 是 |  | nextretry时间 |
| `last_error_code` | `VARCHAR(50)` | 是 |  | last错误编码 |
| `last_error_msg` | `VARCHAR(1000)` | 是 |  | last错误msg |
| `trigger_source` | `VARCHAR(20)` | 否 |  | 触发器来源 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `updated_by` | `BIGINT` | 是 |  |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
