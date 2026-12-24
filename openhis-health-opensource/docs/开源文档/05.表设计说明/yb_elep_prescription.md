# yb_elep_prescription

| 项 | 说明 |
|----|------|
| 表名 | `yb_elep_prescription` |
| 域 | 医保（YB） |
| 说明 | 医保电子处方处方 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 47 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `patient_id` | `BIGINT` | 否 |  | 患者标识 |
| `encounter_id` | `BIGINT` | 否 |  | 就诊标识 |
| `contract_bus_no` | `VARCHAR(64)` | 否 |  | 合同bus编号 |
| `hosp_rxno` | `VARCHAR(64)` | 否 |  | 院内处方号 |
| `hi_rxno` | `VARCHAR(64)` | 是 |  | 医保处方号 |
| `rx_trace_code` | `VARCHAR(128)` | 是 |  | rx追踪编码 |
| `init_rxno` | `VARCHAR(64)` | 是 |  | 初始处方号 |
| `local_status` | `VARCHAR(32)` | 否 |  | local状态 |
| `rx_stas_codg` | `VARCHAR(8)` | 是 |  | 处方状态编码 |
| `rx_used_stas_codg` | `VARCHAR(8)` | 是 |  | 处方使用状态编码 |
| `prsc_time` | `TIMESTAMP` | 是 |  | prsc时间 |
| `prsc_dr_name` | `VARCHAR(64)` | 是 |  | prscdr名称 |
| `prsc_dept_name` | `VARCHAR(128)` | 是 |  | prscdept名称 |
| `main_diag_code` | `VARCHAR(32)` | 是 |  | maindiag编码 |
| `main_diag_name` | `VARCHAR(256)` | 是 |  | maindiag名称 |
| `rx_type_code` | `VARCHAR(8)` | 是 |  | rx类型编码 |
| `drug_summary` | `VARCHAR(512)` | 是 |  | 药品摘要 |
| `line_count` | `INT` | 是 |  | 行数 |
| `prescription_no` | `VARCHAR(64)` | 是 |  | 处方编号 |
| `rept_flag` | `VARCHAR(2)` | 是 |  | rept标志位 |
| `max_rept_cnt` | `INT` | 是 |  | maxrept数量 |
| `reptd_cnt` | `INT` | 是 |  | reptd数量 |
| `vali_end_time` | `TIMESTAMP` | 是 |  | vali结束时间 |
| `platform_synced_at` | `TIMESTAMP` | 是 |  | platformsynced时间 |
| `med_type` | `VARCHAR(16)` | 是 |  | 本方医疗类别（11/14/140104 等）；慢病不写共享 map |
| `dise_codg` | `VARCHAR(32)` | 是 |  | 慢病病种编码（仅电子处方报文） |
| `dise_name` | `VARCHAR(256)` | 是 |  | 慢病病种名称 |
| `mdtrt_id` | `VARCHAR(30)` | 是 |  | 挂号 map(11) 只读缓存的医保就诊号 |
| `psn_no` | `VARCHAR(30)` | 是 |  | 挂号 map(11) 只读缓存的人员编号 |
| `vali_days` | `VARCHAR(8)` | 是 |  | 处方有效天数 |
| `phar_code` | `VARCHAR(32)` | 是 |  | 审方医保药师代码 |
| `phar_name` | `VARCHAR(64)` | 是 |  | 审方药师姓名 |
| `phar_dept_code` | `VARCHAR(32)` | 是 |  | 审方药师科室医保码 |
| `phar_dept_name` | `VARCHAR(128)` | 是 |  | 审方药师科室名称 |
| `phar_profttl_codg` | `VARCHAR(20)` | 是 |  | 审方药师职称编码 |
| `phar_prac_cert_no` | `VARCHAR(64)` | 是 |  | 审方药师执业资格证号 |
| `reviewed_at` | `TIMESTAMP` | 是 |  | 院内医保药师审方时间 |
| `reviewed_by` | `BIGINT` | 是 |  | 审方操作人（zxplat_users.id） |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
