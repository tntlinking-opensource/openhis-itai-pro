# mrms_case_record

| 项 | 说明 |
|----|------|
| 表名 | `mrms_case_record` |
| 域 | 病案（MRMS） |
| 说明 | mrms病案记录 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 38 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `patient_id` | `BIGINT` | 否 |  | 患者标识 |
| `encounter_id` | `BIGINT` | 否 |  | 就诊标识 |
| `medcasno` | `VARCHAR(32)` | 是 |  | 病案号：CR+yyMM+4位年流水；建档即发号；取消入院一律可清 |
| `status_code` | `VARCHAR(32)` | 否 |  | 归档三态：DRAFT / PENDING_ARCHIVE / ARCHIVED（质控不占用本列） |
| `patn_ipt_cnt` | `INTEGER` | 是 |  | patnipt数量 |
| `psn_name` | `VARCHAR(100)` | 是 |  | psn名称 |
| `ipt_no` | `VARCHAR(64)` | 是 |  | ipt编号 |
| `gend_code` | `VARCHAR(16)` | 是 |  | gend编码 |
| `adm_time` | `TIMESTAMP` | 是 |  | adm时间 |
| `dscg_time` | `TIMESTAMP` | 是 |  | dscg时间 |
| `adm_caty_name` | `VARCHAR(100)` | 是 |  | admcaty名称 |
| `dscg_caty_name` | `VARCHAR(100)` | 是 |  | dscgcaty名称 |
| `chfdr_name` | `VARCHAR(50)` | 是 |  | chfdr名称 |
| `main_diag_name` | `VARCHAR(200)` | 是 |  | maindiag名称 |
| `return_reason` | `VARCHAR(500)` | 是 |  | return原因 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `atddr_practitioner_id` | `BIGINT` | 是 |  | atddr医护人员标识 |
| `atddr_name` | `VARCHAR(50)` | 是 |  | atddr名称 |
| `archived_at` | `TIMESTAMP` | 是 |  | archived时间 |
| `archived_by` | `BIGINT` | 是 |  | 归档人 |
| `quality_grade_code` | `VARCHAR(16)` | 是 |  | 质控等级编码 |
| `chs_upload_status_code` | `VARCHAR(32)` | 是 |  | 4401上传状态冗余 |
| `chs_upload_at` | `TIMESTAMP` | 是 |  | 最近4401上传时间 |
| `chs_upload_error` | `TEXT` | 是 |  | 最近4401上传错误摘要 |
| `settle_upload_status_code` | `VARCHAR(8)` | 是 |  | 结算清单上传：0未传/1已传未提交/2已提交 |
| `setl_list_id` | `VARCHAR(64)` | 是 |  | 4101A 平台返回清单流水号 setl_list_id |
| `settle_upload_at` | `TIMESTAMP` | 是 |  | 最近结算清单上传/提交时间 |
| `settle_upload_error` | `TEXT` | 是 |  | 最近结算清单上传错误摘要 |
| `unarchive_reason` | `VARCHAR(500)` | 是 |  | 解档原因 |
| `certno` | `VARCHAR(32)` | 是 |  | 列表冗余：证件号码（同步自首页 certno） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
