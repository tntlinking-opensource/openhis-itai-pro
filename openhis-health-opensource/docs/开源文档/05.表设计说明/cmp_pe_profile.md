# cmp_pe_profile

| 项 | 说明 |
|----|------|
| 表名 | `cmp_pe_profile` |
| 域 | 校务（Campus） |
| 说明 | 公费资格档案 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 22 |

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
| `subject_type_enum` | `varchar(32)` | 否 |  |  |
| `subject_id` | `int8` | 否 |  |  |
| `patient_id` | `int8` | 是 |  |  |
| `card_no` | `varchar(64)` | 是 |  | 公费卡号/二维码（← peis student.bus_no；非 Patient.bus_no） |
| `medical_code` | `varchar(64)` | 是 |  |  |
| `gf_status_enum` | `varchar(32)` | 否 | 'UNKNOWN' | NOT_ELIGIBLE/ELIGIBLE/UNKNOWN（← gf_status 0\|1/2） |
| `category_enum` | `varchar(32)` | 是 |  |  |
| `valid_from` | `timestamptz(6)` | 是 |  |  |
| `valid_to` | `timestamptz(6)` | 是 |  |  |
| `eligible_flag` | `bool` | 否 | true |  |
| `remark` | `varchar(512)` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
