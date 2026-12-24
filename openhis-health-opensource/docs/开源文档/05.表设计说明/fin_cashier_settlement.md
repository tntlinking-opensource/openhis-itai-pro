# fin_cashier_settlement

| 项 | 说明 |
|----|------|
| 表名 | `fin_cashier_settlement` |
| 域 | 财务（FIN） |
| 说明 | 收费员交账头表（交账批次；审批流） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `created_at` | `TIMESTAMPTZ(6)` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMPTZ(6)` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMPTZ(6)` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `version` | `INT4` | 否 | 0 | 乐观锁版本号 |
| `bus_no` | `VARCHAR(64)` | 否 |  | 交账单号 |
| `type_enum` | `VARCHAR(32)` | 否 |  | 交账类型：OP_PAYMENT/IP_PAYMENT/OP_PHARMACY/IP_PHARMACY |
| `status_enum` | `VARCHAR(32)` | 否 |  | 审批状态：SUBMITTED/APPROVED/REJECTED/WITHDRAWN |
| `org_id` | `BIGINT` | 是 |  | 交账所属科室（收款必填，药房可空） |
| `location_id` | `BIGINT` | 是 |  | 交账药房/窗口（药房必填，收款侧可选） |
| `date_from` | `TIMESTAMPTZ(6)` | 是 |  | 交账业务日窗起 |
| `date_to` | `TIMESTAMPTZ(6)` | 是 |  | 交账业务日窗止 |
| `payment_count` | `INT4` | 是 |  | 本次挂载笔数快照（费用=payment；药房=dispense 行数） |
| `total_income` | `NUMERIC(19, 6)` | 是 |  | 本次交账总收入净额快照 |
| `practitioner_ids` | `TEXT` | 是 |  | 窗内收费人/发药人快照，逗号分隔 Long |
| `submitter_id` | `INT8` | 否 |  | 交账提交人 |
| `submitted_at` | `TIMESTAMPTZ(6)` | 否 |  | 交账提交时间 |
| `approver_id` | `INT8` | 是 |  | 审批人 |
| `approved_at` | `TIMESTAMPTZ(6)` | 是 |  | 审批时间 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
