# peis_contract_type

| 项 | 说明 |
|----|------|
| 表名 | `peis_contract_type` |
| 域 | 体检（PEIS） |
| 说明 | 团检合同类型字典（号源分池维度；booking 只读） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 14 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 是 |  |  |
| `type_code` | `VARCHAR(32)` | 否 |  | 类型编码：STUDENT/STAFF/ENTERPRISE/WALK_IN 等 |
| `type_name` | `VARCHAR(64)` | 否 |  | 显示名称 |
| `sort_order` | `INT` | 否 | 0 | 排序号，越小越靠前 |
| `enabled_flag` | `BOOLEAN` | 否 | TRUE | 是否启用 |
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
