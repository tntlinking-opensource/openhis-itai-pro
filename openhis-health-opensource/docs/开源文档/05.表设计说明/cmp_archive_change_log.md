# cmp_archive_change_log

| 项 | 说明 |
|----|------|
| 表名 | `cmp_archive_change_log` |
| 域 | 校务（Campus） |
| 说明 | 学生/教职工档案字段级变更 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 否 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `subject_type_enum` | `varchar(32)` | 否 |  |  |
| `subject_id` | `int8` | 否 |  |  |
| `change_type_enum` | `varchar(32)` | 否 |  |  |
| `field_name` | `varchar(128)` | 否 |  |  |
| `old_value` | `text` | 是 |  |  |
| `new_value` | `text` | 是 |  |  |
| `operator_id` | `int8` | 是 |  |  |
| `operator_name` | `varchar(128)` | 是 |  |  |
| `change_time` | `timestamptz(6)` | 否 |  |  |
| `change_source_enum` | `varchar(32)` | 否 |  |  |
| `campus_code` | `varchar(64)` | 是 |  |  |
| `batch_id` | `varchar(64)` | 否 |  |  |
| `remark` | `varchar(512)` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
