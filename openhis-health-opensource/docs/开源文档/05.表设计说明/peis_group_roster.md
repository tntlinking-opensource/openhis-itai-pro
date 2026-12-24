# peis_group_roster

| 项 | 说明 |
|----|------|
| 表名 | `peis_group_roster` |
| 域 | 体检（PEIS） |
| 说明 | — |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 25 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |
| `org_id` | `BIGINT` | 是 |  |  |
| `batch_id` | `BIGINT` | 否 |  |  |
| `company_id` | `BIGINT` | 是 |  | 受检者所在单位树节点（可与合同挂点不同） |
| `patient_id` | `BIGINT` | 是 |  |  |
| `full_name` | `VARCHAR(128)` | 否 |  |  |
| `id_card_no` | `VARCHAR(32)` | 是 |  |  |
| `student_no` | `VARCHAR(64)` | 是 |  |  |
| `employee_no` | `VARCHAR(64)` | 是 |  |  |
| `college_id` | `BIGINT` | 是 |  |  |
| `class_name` | `VARCHAR(128)` | 是 |  |  |
| `mobile_phone` | `VARCHAR(32)` | 是 |  |  |
| `encounter_id` | `BIGINT` | 是 |  |  |
| `selected_package_activity_id` | `BIGINT` | 是 |  | 已选定套餐 AD；建单前可为空 |
| `pay_status_code` | `VARCHAR(32)` | 否 | 'UNPAID' |  |
| `arrival_status_code` | `VARCHAR(32)` | 否 | 'PENDING' |  |
| `created_at` | `TIMESTAMPTZ` | 否 |  |  |
| `updated_at` | `TIMESTAMPTZ` | 是 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |
| `version` | `INT` | 否 | 0 |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
