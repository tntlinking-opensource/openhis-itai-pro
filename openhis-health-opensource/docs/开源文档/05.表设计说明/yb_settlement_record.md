# yb_settlement_record

| 项 | 说明 |
|----|------|
| 表名 | `yb_settlement_record` |
| 域 | 医保（YB） |
| 说明 | 医保 settlement record |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 59 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `encounter_id` | `BIGINT` | 否 |  | 就诊标识 |
| `payment_id` | `BIGINT` | 是 |  | 支付标识 |
| `pre_settle_id` | `BIGINT` | 是 |  | presettle标识 |
| `chrg_bchno` | `VARCHAR(30)` | 否 |  | 收费批次号 |
| `setl_id` | `VARCHAR(30)` | 否 |  | 结算标识 |
| `mdtrt_id` | `VARCHAR(30)` | 否 |  | 就诊标识 |
| `psn_no` | `VARCHAR(30)` | 否 |  | psn编号 |
| `medfee_sumamt` | `NUMERIC(18, 2)` | 是 |  | 医疗费总额 |
| `fund_pay_sumamt` | `NUMERIC(18, 2)` | 是 |  | fund支付sumamt |
| `acct_pay` | `NUMERIC(18, 2)` | 是 |  | acct支付 |
| `psn_cash_pay` | `NUMERIC(18, 2)` | 是 |  | psncash支付 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `settle_mode` | `VARCHAR(20)` | 是 |  | 结算模式 |
| `psn_name` | `VARCHAR(50)` | 是 |  | 人员姓名 |
| `insutype` | `VARCHAR(6)` | 是 |  | 险种类型 |
| `med_type` | `VARCHAR(6)` | 是 |  | 医疗类别 |
| `setl_time` | `TIMESTAMP` | 是 |  | 结算时间 |
| `fulamt_ownpay_amt` | `NUMERIC(18, 2)` | 是 |  | 全自费金额 |
| `overlmt_selfpay` | `NUMERIC(18, 2)` | 是 |  | 超限价自费费用 |
| `preselfpay_amt` | `NUMERIC(18, 2)` | 是 |  | 先行自付金额 |
| `inscp_scp_amt` | `NUMERIC(18, 2)` | 是 |  | 符合政策范围金额 |
| `hifp_pay` | `NUMERIC(18, 2)` | 是 |  | 基本医疗保险统筹基金支出 |
| `cvlserv_pay` | `NUMERIC(18, 2)` | 是 |  | 公务员医疗补助资金支出 |
| `hifmi_pay` | `NUMERIC(18, 2)` | 是 |  | 居民大病保险资金支出 |
| `hifob_pay` | `NUMERIC(18, 2)` | 是 |  | 职工大额医疗费用补助基金支出 |
| `hifes_pay` | `NUMERIC(18, 2)` | 是 |  | 企业补充医疗保险基金支出 |
| `cvlserv_flag` | `VARCHAR(3)` | 是 |  | 公务员标志 |
| `pool_prop_selfpay` | `NUMERIC(18, 2)` | 是 |  | 基本医疗保险统筹基金支付比例 |
| `maf_pay` | `NUMERIC(18, 2)` | 是 |  | 医疗救助基金支出 |
| `oth_pay` | `NUMERIC(18, 2)` | 是 |  | 其他支出 |
| `psn_part_amt` | `NUMERIC(18, 2)` | 是 |  | 个人负担总金额 |
| `hosp_part_amt` | `NUMERIC(18, 2)` | 是 |  | 医院负担金额 |
| `balc` | `NUMERIC(18, 2)` | 是 |  | 余额 |
| `acct_mulaid_pay` | `NUMERIC(18, 2)` | 是 |  | 个人账户共济支付金额 |
| `psn_type` | `VARCHAR(6)` | 是 |  | 人员类别 |
| `act_pay_dedc` | `NUMERIC(18, 2)` | 是 |  | 实际支付起付线 |
| `hifdm_pay` | `NUMERIC(18, 2)` | 是 |  | 伤残人员医疗保障基金支出 |
| `exp_content` | `TEXT` | 是 |  | 扩展内容JSON |
| `medins_setl_id` | `VARCHAR(30)` | 是 |  | 医药机构结算ID |
| `msgid_2207` | `VARCHAR(64)` | 是 |  | 2207发送方报文ID |
| `clr_optins` | `VARCHAR(6)` | 是 |  | 清算经办机构 |
| `clr_way` | `VARCHAR(6)` | 是 |  | 清算方式 |
| `clr_type` | `VARCHAR(6)` | 是 |  | 清算类别 |
| `fund_breakdown_json` | `TEXT` | 是 |  | 基金分项JSON |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `account_id` | `BIGINT` | 是 |  | 账户标识 |
| `encounter_class` | `VARCHAR(8)` | 否 | 'AMB' | 就诊class |
| `status` | `VARCHAR(16)` | 否 | 'CONFIRMED' | 状态 |
| `retail_medfee_sumamt` | `NUMERIC(16, 2)` | 是 |  | 院内收费合计（charge_item.total_price） |
| `upload_medfee_sumamt` | `NUMERIC(16, 2)` | 是 |  | 费用上传明细合计（pric×cnt） |
| `retail_upload_diff_amt` | `NUMERIC(16, 2)` | 是 |  | 零售−上传分差（retail−upload）；日结勾稽 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
