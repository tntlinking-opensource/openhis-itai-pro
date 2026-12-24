# yb_clear_apply

| 项 | 说明 |
|----|------|
| 表名 | `yb_clear_apply` |
| 域 | 医保（YB） |
| 说明 | 医保 clear apply |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 23 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `contract_bus_no` | `VARCHAR(64)` | 否 |  | 合同bus编号 |
| `clr_type` | `VARCHAR(30)` | 是 |  | clr类型 |
| `clr_optins` | `VARCHAR(6)` | 是 |  | 清算经办机构 |
| `begndate` | `DATE` | 是 |  | 开始日期 |
| `enddate` | `DATE` | 是 |  | 结束日期 |
| `medfee_sumamt` | `NUMERIC(18, 2)` | 是 |  | 医疗费总额 |
| `med_sumfee` | `NUMERIC(18, 2)` | 是 |  | 医保费用总额 |
| `fund_appy_sum` | `NUMERIC(18, 2)` | 是 |  | 基金申请总额 |
| `cash_payamt` | `NUMERIC(18, 2)` | 是 |  | 现金支付金额 |
| `acct_pay` | `NUMERIC(18, 2)` | 是 |  | acct支付 |
| `clr_appy_evt_id` | `VARCHAR(30)` | 是 |  | clrappyevt标识 |
| `clr_stas` | `VARCHAR(6)` | 是 |  | clr状态 |
| `status` | `VARCHAR(16)` | 否 |  | 状态 |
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
