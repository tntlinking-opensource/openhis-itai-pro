# ter_concept

| 项 | 说明 |
|----|------|
| 表名 | `ter_concept` |
| 域 | 术语（TER） |
| 说明 | 编码概念 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `code_system_id` | `BIGINT` | 否 |  | 编码概念 |
| `code` | `VARCHAR(100)` | 否 |  | 编码 |
| `display` | `VARCHAR(500)` | 否 |  | 显示名称 |
| `definition` | `TEXT` | 是 |  | 定义 |
| `parent_id` | `BIGINT` | 是 |  | parent标识 |
| `sort_order` | `BIGINT` | 是 |  | 父概念（支持层级结构，可选） / private Concept parent |
| `is_active` | `BOOLEAN` | 否 | TRUE | 是否启用 |
| `css_class` | `VARCHAR(100)` | 是 |  | CSS样式类 |
| `list_class` | `VARCHAR(100)` | 是 |  | 列表样式类 |
| `is_default` | `VARCHAR(1)` | 是 |  | 是否默认 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `created_at` | `TIMESTAMP` | 否 | CURRENT_TIMESTAMP | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |

## 备注

数据库外键：

- `code_system_id` → `ter_code_system.id`
- `parent_id` → `ter_concept.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
