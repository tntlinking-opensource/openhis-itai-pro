# cmp_campus_college

| 项 | 说明 |
|----|------|
| 表名 | `cmp_campus_college` |
| 域 | 校务（Campus） |
| 说明 | 学院/部主数据（替代 peis_company_college） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 否 |  |  |
| `org_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `college_code` | `varchar(64)` | 否 |  |  |
| `college_name` | `varchar(128)` | 否 |  |  |
| `external_college_id` | `varchar(64)` | 是 |  |  |
| `campus_site_id` | `int8` | 是 |  |  |
| `active_flag` | `bool` | 否 | true |  |
| `sort_order` | `int4` | 否 | 0 |  |
| `remark` | `varchar(512)` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
