# zxplat_roles

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_roles` |
| 域 | 平台 |
| 说明 | 系统角色 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `name` | `VARCHAR(256)` | 否 |  | 角色名称（唯一） |
| `display_name` | `VARCHAR(256)` | 是 |  | 显示名称 |
| `code` | `VARCHAR(256)` | 是 |  | 角色编码 |
| `description` | `TEXT` | 是 |  | 描述 |
| `is_default` | `BOOLEAN` | 否 | false | 是否默认角色 |
| `is_static` | `BOOLEAN` | 否 | false | 是否静态角色（不可删） |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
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
