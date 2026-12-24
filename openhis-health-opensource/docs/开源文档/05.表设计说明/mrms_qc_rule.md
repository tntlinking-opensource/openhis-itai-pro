# mrms_qc_rule

| 项 | 说明 |
|----|------|
| 表名 | `mrms_qc_rule` |
| 域 | 病案（MRMS） |
| 说明 | 病案质控规则 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `rule_code` | `VARCHAR(64)` | 否 |  | 规则编码 |
| `rule_name` | `VARCHAR(200)` | 否 |  | 规则名称 |
| `severity_code` | `VARCHAR(16)` | 否 |  | 严重级别编码 |
| `category_code` | `VARCHAR(32)` | 否 |  | 规则分类编码 |
| `enabled` | `BOOLEAN` | 否 | TRUE | 是否启用 |
| `expression_json` | `TEXT` | 是 |  | 规则表达式 JSON |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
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
