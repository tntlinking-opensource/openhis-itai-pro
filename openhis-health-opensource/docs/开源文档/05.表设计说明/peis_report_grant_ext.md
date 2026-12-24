# peis_report_grant_ext

| 项 | 说明 |
|----|------|
| 表名 | `peis_report_grant_ext` |
| 域 | 体检（PEIS） |
| 说明 | 体检报告发放/签收扩展（1:1 DiagnosticReport） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `diagnostic_report_id` | `int8` | 否 |  | 总检报告标识（主键） |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `org_id` | `int8` | 是 |  | 机构标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `grant_status_enum` | `varchar(64)` | 否 | 'pending' | 发放状态枚举 |
| `grant_time` | `timestamptz(6)` | 是 |  | 发放时间 |
| `grant_by` | `int8` | 是 |  | 发放人标识 |
| `recipient_name` | `varchar(255)` | 是 |  | 签收人姓名 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
