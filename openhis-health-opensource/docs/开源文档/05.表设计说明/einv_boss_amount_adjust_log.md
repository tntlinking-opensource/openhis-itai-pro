# einv_boss_amount_adjust_log

| 项 | 说明 |
|----|------|
| 表名 | `einv_boss_amount_adjust_log` |
| 域 | 电子票据 |
| 说明 | einvBoss金额adjust日志 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 9 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `document_id` | `BIGINT` | 否 |  | 文档标识 |
| `operator_id` | `BIGINT` | 否 |  | 操作人标识 |
| `before_total` | `DECIMAL(14,2)` | 否 |  | before合计 |
| `after_total` | `DECIMAL(14,2)` | 否 |  | after合计 |
| `diff_json` | `TEXT` | 是 |  | 差异JSON |
| `reason` | `VARCHAR(500)` | 否 |  | 原因 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
