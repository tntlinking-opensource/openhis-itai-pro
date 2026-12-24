# cln_procedure_performer

| 项 | 说明 |
|----|------|
| 表名 | `cln_procedure_performer` |
| 域 | 临床（CLN） |
| 说明 | 临床 procedure performer |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `procedure_id` | `int8` | 否 |  | 处置标识 |
| `function_code` | `varchar(255)` | 是 |  | function编码 |
| `start_time` | `timestamptz(6)` | 否 |  | 开始时间 |
| `end_time` | `timestamptz(6)` | 是 |  | 结束时间 |
| `practitioner_id` | `int8` | 否 |  | 医护人员标识 |
| `org_from_id` | `varchar(255)` | 是 |  | orgfrom标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
