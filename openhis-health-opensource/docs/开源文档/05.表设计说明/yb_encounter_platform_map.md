# yb_encounter_platform_map

| 项 | 说明 |
|----|------|
| 表名 | `yb_encounter_platform_map` |
| 域 | 医保（YB） |
| 说明 | 医保 encounter platform map |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `encounter_id` | `BIGINT` | 否 |  | 就诊标识 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `mdtrt_id` | `VARCHAR(30)` | 否 |  | 就诊标识 |
| `psn_no` | `VARCHAR(30)` | 是 |  | psn编号 |
| `ipt_otp_no` | `VARCHAR(30)` | 是 |  | iptotp编号 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `med_type` | `VARCHAR(6)` | 否 | '11' | med类型 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
