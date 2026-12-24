# yb_recon_daily

| 项 | 说明 |
|----|------|
| 表名 | `yb_recon_daily` |
| 域 | 医保（YB） |
| 说明 | 医保 recon daily |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 22 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `contract_bus_no` | `VARCHAR(64)` | 否 |  | 合同bus编号 |
| `insutype` | `VARCHAR(6)` | 是 |  | 险种类型 |
| `clr_type` | `VARCHAR(6)` | 是 |  | clr类型 |
| `setl_optins` | `VARCHAR(6)` | 是 |  | 结算optins |
| `stmt_begndate` | `DATE` | 是 |  | stmt开始日期 |
| `stmt_enddate` | `DATE` | 是 |  | stmt结束日期 |
| `medfee_sumamt` | `NUMERIC(18, 2)` | 是 |  | 医疗费总额 |
| `fund_pay_sumamt` | `NUMERIC(18, 2)` | 是 |  | fund支付sumamt |
| `acct_pay` | `NUMERIC(18, 2)` | 是 |  | acct支付 |
| `fixmedins_setl_cnt` | `INTEGER` | 是 |  | fixmedins结算数量 |
| `stmt_rslt` | `VARCHAR(6)` | 是 |  | stmt结果 |
| `stmt_rslt_dscr` | `VARCHAR(200)` | 是 |  | stmt结果dscr |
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
