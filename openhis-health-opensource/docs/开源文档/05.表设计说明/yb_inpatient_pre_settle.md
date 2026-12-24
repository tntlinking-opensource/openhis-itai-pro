# yb_inpatient_pre_settle

| 项 | 说明 |
|----|------|
| 表名 | `yb_inpatient_pre_settle` |
| 域 | 医保（YB） |
| 说明 | 医保 inpatient pre settle |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 39 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `payment_draft_id` | `BIGINT` | 否 |  | 支付draft标识 |
| `encounter_id` | `BIGINT` | 否 |  | 就诊标识 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `contract_bus_no` | `VARCHAR(64)` | 否 |  | 合同bus编号 |
| `mdtrt_id` | `VARCHAR(30)` | 否 |  | 就诊标识 |
| `psn_no` | `VARCHAR(30)` | 否 |  | psn编号 |
| `med_type` | `VARCHAR(6)` | 是 |  | med类型 |
| `mid_setl_flag` | `VARCHAR(3)` | 是 |  | mid结算标志位 |
| `settle_mode` | `VARCHAR(20)` | 是 |  | 结算模式 |
| `medfee_sumamt` | `NUMERIC(18, 2)` | 是 |  | 医疗费总额 |
| `fund_pay_sumamt` | `NUMERIC(18, 2)` | 是 |  | fund支付sumamt |
| `acct_pay` | `NUMERIC(18, 2)` | 是 |  | acct支付 |
| `psn_cash_pay` | `NUMERIC(18, 2)` | 是 |  | psncash支付 |
| `charge_item_ids` | `TEXT` | 是 |  | 收费项ids |
| `setl_id` | `VARCHAR(30)` | 是 |  | 结算标识 |
| `status` | `VARCHAR(16)` | 否 |  | 状态 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `insuplc_admdvs` | `VARCHAR(6)` | 是 |  | 参保地医保区划 |
| `mdtrt_cert_type` | `VARCHAR(3)` | 是 |  | 就诊cert类型 |
| `mdtrt_cert_no` | `VARCHAR(2048)` | 是 |  | 就诊cert编号 |
| `insutype` | `VARCHAR(6)` | 是 |  | 险种类型 |
| `acct_used_flag` | `VARCHAR(1)` | 是 |  | 个人账户使用标志 |
| `psn_setlway` | `VARCHAR(6)` | 是 |  | 个人结算方式 |
| `fulamt_ownpay_amt` | `NUMERIC(18, 2)` | 是 |  | 全自费金额 |
| `overlmt_selfpay` | `NUMERIC(18, 2)` | 是 |  | 超限价自费费用 |
| `preselfpay_amt` | `NUMERIC(18, 2)` | 是 |  | 先行自付金额 |
| `inscp_scp_amt` | `NUMERIC(18, 2)` | 是 |  | 符合政策范围金额 |
| `retail_medfee_sumamt` | `NUMERIC(16, 2)` | 是 |  | 院内收费合计（charge_item.total_price） |
| `upload_medfee_sumamt` | `NUMERIC(16, 2)` | 是 |  | 2301 上传明细合计（pric×cnt） |
| `retail_upload_diff_amt` | `NUMERIC(16, 2)` | 是 |  | 零售−上传分差（retail−upload） |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `account_id` | `BIGINT` | 是 |  | 账户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
