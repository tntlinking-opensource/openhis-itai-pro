# ter_code_system

| 项 | 说明 |
|----|------|
| 表名 | `ter_code_system` |
| 域 | 术语（TER） |
| 说明 | 编码系统 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 14 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `name` | `VARCHAR(100)` | 否 |  | 编码系统 |
| `title` | `VARCHAR(200)` | 是 |  | 编码系统标题 |
| `description` | `TEXT` | 是 |  | 描述 |
| `version` | `VARCHAR(50)` | 是 | '1.0' | 乐观锁版本号 |
| `status` | `VARCHAR(255)` | 否 |  | 状态：draft |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `created_at` | `TIMESTAMP` | 否 | CURRENT_TIMESTAMP | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
