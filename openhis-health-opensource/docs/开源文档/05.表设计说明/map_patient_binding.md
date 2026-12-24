# map_patient_binding

| 项 | 说明 |
|----|------|
| 表名 | `map_patient_binding` |
| 域 | 小程序 |
| 说明 | 微信账号 ↔ 就诊人绑定 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 否 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `wechat_account_id` | `int8` | 否 |  |  |
| `patient_id` | `int8` | 否 |  |  |
| `bind_channel_enum` | `varchar(32)` | 否 |  |  |
| `campus_ref_type` | `varchar(32)` | 是 |  |  |
| `campus_ref_id` | `int8` | 是 |  |  |
| `campus_biz_no` | `varchar(64)` | 是 |  |  |
| `is_default` | `bool` | 否 | false |  |
| `bound_at` | `timestamptz(6)` | 否 |  |  |
| `unbound_at` | `timestamptz(6)` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
