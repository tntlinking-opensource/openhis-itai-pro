# einv_charge_contrast

| 项 | 说明 |
|----|------|
| 表名 | `einv_charge_contrast` |
| 域 | 电子票据 |
| 说明 | einv收费对照 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 13 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `org_id` | `BIGINT` | 是 |  | 机构标识 |
| `internal_code` | `VARCHAR(50)` | 否 |  | 内部编码 |
| `boss_charge_code` | `VARCHAR(50)` | 否 |  | Boss收费编码 |
| `boss_charge_name` | `VARCHAR(200)` | 是 |  | Boss收费名称 |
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
