# msfx_supplier_map

| 项 | 说明 |
|----|------|
| 表名 | `msfx_supplier_map` |
| 域 | 码上放心 |
| 说明 | HIS 供应商与码上放心企业对照 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |
| `supplier_id` | `BIGINT` | 否 |  | HIS cus_supplier.id |
| `msfx_ent_id` | `VARCHAR(64)` | 否 |  | 码上放心 ent_id（102/202 from/to） |
| `msfx_ref_ent_id` | `VARCHAR(64)` | 是 |  | 码上放心 ref_ent_id |
| `msfx_ent_name` | `VARCHAR(200)` | 是 |  | 平台企业名称快照 |
| `remark` | `VARCHAR(500)` | 是 |  |  |
| `version` | `INTEGER` | 否 | 0 |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `created_at` | `TIMESTAMP` | 否 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
