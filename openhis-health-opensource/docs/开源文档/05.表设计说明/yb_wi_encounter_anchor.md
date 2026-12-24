# yb_wi_encounter_anchor

| 项 | 说明 |
|----|------|
| 表名 | `yb_wi_encounter_anchor` |
| 域 | 医保（YB） |
| 说明 | — |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `encounter_id` | `BIGINT` | 否 |  |  |
| `contract_id` | `BIGINT` | 否 |  |  |
| `psn_no` | `VARCHAR(30)` | 是 |  |  |
| `qualification_id` | `VARCHAR(64)` | 是 |  |  |
| `qualification_status` | `VARCHAR(16)` | 否 | 'NONE' |  |
| `ipt_otp_no` | `VARCHAR(30)` | 是 |  |  |
| `injure_affirm_id` | `VARCHAR(64)` | 是 |  |  |
| `adm_diag_code` | `VARCHAR(32)` | 是 |  |  |
| `med_type` | `VARCHAR(6)` | 是 | '12' |  |
| `platform_registered` | `BOOLEAN` | 是 |  |  |
| `has_active_fee_upload` | `BOOLEAN` | 是 | FALSE |  |
| `setl_id` | `VARCHAR(30)` | 是 |  |  |
| `created_at` | `TIMESTAMP` | 否 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
