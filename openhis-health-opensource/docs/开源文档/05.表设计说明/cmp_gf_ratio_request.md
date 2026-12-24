# cmp_gf_ratio_request

| 项 | 说明 |
|----|------|
| 表名 | `cmp_gf_ratio_request` |
| 域 | 校务（Campus） |
| 说明 | 公费比例调整申请（按收费模式分存） |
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
| `request_no` | `varchar(64)` | 否 |  |  |
| `charge_mode_enum` | `varchar(32)` | 否 |  | SELF_PAY_GF \| AFTER_YB_GF |
| `item_code` | `varchar(64)` | 否 |  |  |
| `old_ratio` | `numeric(10, 6)` | 是 |  |  |
| `new_ratio` | `numeric(10, 6)` | 否 |  |  |
| `status_enum` | `varchar(32)` | 否 |  |  |
| `flow_instance_id` | `varchar(128)` | 是 |  |  |
| `applicant_id` | `int8` | 是 |  |  |
| `applicant_name` | `varchar(128)` | 是 |  |  |
| `approve_time` | `timestamptz(6)` | 是 |  |  |
| `remark` | `varchar(512)` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
