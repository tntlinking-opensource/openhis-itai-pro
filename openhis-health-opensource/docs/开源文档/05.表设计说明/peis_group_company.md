# peis_group_company

| 项 | 说明 |
|----|------|
| 表名 | `peis_group_company` |
| 域 | 体检（PEIS） |
| 说明 | — |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |
| `org_id` | `BIGINT` | 是 |  |  |
| `parent_id` | `BIGINT` | 是 |  | 上级单位节点；空表示根节点 |
| `name` | `VARCHAR(128)` | 否 |  |  |
| `campus_college_id` | `BIGINT` | 是 |  |  |
| `contact_name` | `VARCHAR(64)` | 是 |  |  |
| `contact_phone` | `VARCHAR(32)` | 是 |  |  |
| `created_at` | `TIMESTAMPTZ` | 否 |  |  |
| `updated_at` | `TIMESTAMPTZ` | 是 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |
| `version` | `INT` | 否 | 0 |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
