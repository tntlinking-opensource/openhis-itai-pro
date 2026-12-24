# yb_clinic_fee_upload

| 项 | 说明 |
|----|------|
| 表名 | `yb_clinic_fee_upload` |
| 域 | 医保（YB） |
| 说明 | 2204 门诊费用上传及平台分割结果 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 28 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `encounter_id` | `BIGINT` | 否 |  | 就诊标识 |
| `charge_item_id` | `BIGINT` | 否 |  | 收费项标识 |
| `feedetl_sn` | `VARCHAR(30)` | 否 |  | 费用明细流水号 |
| `mdtrt_id` | `VARCHAR(30)` | 否 |  | 就诊标识 |
| `chrg_bchno` | `VARCHAR(30)` | 否 |  | 收费批次号 |
| `pre_settle_id` | `BIGINT` | 是 |  | 预结算标识 |
| `upload_status` | `VARCHAR(16)` | 否 |  | 上传状态 |
| `det_item_fee_sumamt` | `NUMERIC(18, 2)` | 是 |  | 明细项目费用总额 |
| `chrgitm_lv` | `VARCHAR(3)` | 是 |  | 收费项目等级 |
| `med_chrgitm_type` | `VARCHAR(6)` | 是 |  | 医疗收费项目类别 |
| `selfpay_prop` | `NUMERIC(5, 4)` | 是 |  | 自付比例 |
| `fulamt_ownpay_amt` | `NUMERIC(18, 2)` | 是 |  | 全自费金额 |
| `overlmt_amt` | `NUMERIC(18, 2)` | 是 |  | 超限价金额 |
| `preselfpay_amt` | `NUMERIC(18, 2)` | 是 |  | 先行自付金额 |
| `inscp_scp_amt` | `NUMERIC(18, 2)` | 是 |  | 符合政策范围金额 |
| `lmt_used_flag` | `VARCHAR(3)` | 是 |  | 限制使用标志 |
| `platform_memo` | `VARCHAR(500)` | 是 |  | 平台备注 |
| `platform_result_json` | `TEXT` | 是 |  | 平台分割结果JSON |
| `uploaded_at` | `TIMESTAMP` | 是 |  | 上传时间 |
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
