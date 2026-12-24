# zxplat_security_logs

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_security_logs` |
| 域 | 平台 |
| 说明 | 安全审计日志 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `user_id` | `BIGINT` | 是 |  | 用户标识 |
| `user_name` | `VARCHAR(256)` | 是 |  | 用户名称 |
| `action` | `VARCHAR(64)` | 否 |  | 操作动作 |
| `client_ip` | `VARCHAR(64)` | 是 |  | 客户端ip |
| `user_agent` | `VARCHAR(512)` | 是 |  | 用户agent |
| `result` | `VARCHAR(32)` | 是 |  | 结果 |
| `failure_reason` | `VARCHAR(512)` | 是 |  | failure原因 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `extra_properties` | `JSONB` | 是 |  | 扩展属性 JSON |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | false | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
