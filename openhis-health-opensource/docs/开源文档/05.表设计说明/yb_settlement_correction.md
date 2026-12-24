# yb_settlement_correction

| 项 | 说明 |
|----|------|
| 表名 | `yb_settlement_correction` |
| 域 | 医保（YB） |
| 说明 | 2601 冲正交易审计凭证 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `settlement_record_id` | `BIGINT` | 是 |  | 结算记录标识 |
| `psn_no` | `VARCHAR(30)` | 否 |  | psn编号 |
| `omsgid` | `VARCHAR(30)` | 否 |  | 原发送方报文ID |
| `oinfno` | `VARCHAR(4)` | 否 |  | 原交易编号 |
| `encounter_class` | `VARCHAR(8)` | 是 |  | 就诊class |
| `invoke_log_id` | `BIGINT` | 是 |  | 调用日志标识 |
| `corrected_at` | `TIMESTAMP` | 否 |  | 冲正时间 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
