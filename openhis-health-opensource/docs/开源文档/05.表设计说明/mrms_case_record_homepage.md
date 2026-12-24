# mrms_case_record_homepage

| 项 | 说明 |
|----|------|
| 表名 | `mrms_case_record_homepage` |
| 域 | 病案（MRMS） |
| 说明 | mrms病案记录首页 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 112 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `case_record_id` | `BIGINT` | 否 |  | 病案记录标识 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `version_no` | `INTEGER` | 否 | 1 | version编号 |
| `frozen` | `BOOLEAN` | 否 | FALSE | 是否冻结 |
| `ipt_medcas_hmpg_sn` | `VARCHAR(30)` | 是 |  | 住院病案首页流水号 |
| `field_sources_json` | `TEXT` | 是 |  | 字段sourcesJSON |
| `psn_name` | `VARCHAR(100)` | 是 |  | psn名称 |
| `gend_code` | `VARCHAR(16)` | 是 |  | gend编码 |
| `brdy` | `DATE` | 是 |  | 字段：brdy |
| `ntly_code` | `VARCHAR(16)` | 是 |  | ntly编码 |
| `naty_code` | `VARCHAR(16)` | 是 |  | naty编码 |
| `certno` | `VARCHAR(32)` | 是 |  | 字段：certno |
| `prfs_code` | `VARCHAR(16)` | 是 |  | prfs编码 |
| `mrg_stas_code` | `VARCHAR(16)` | 是 |  | mrgstas编码 |
| `curr_addr` | `VARCHAR(500)` | 是 |  | 字段：curr addr |
| `psn_tel` | `VARCHAR(32)` | 是 |  | 字段：psn tel |
| `coner_name` | `VARCHAR(100)` | 是 |  | coner名称 |
| `coner_tel` | `VARCHAR(32)` | 是 |  | 字段：coner tel |
| `coner_rlts_code` | `VARCHAR(16)` | 是 |  | 联系人关系字典码（4401 coner_rlts） |
| `coner_addr` | `VARCHAR(500)` | 是 |  | 联系人地址（4401 coner_addr） |
| `ipt_no` | `VARCHAR(64)` | 是 |  | ipt编号 |
| `adm_way_code` | `VARCHAR(16)` | 是 |  | admway编码 |
| `adm_caty_code` | `VARCHAR(32)` | 是 |  | admcaty编码 |
| `adm_caty_name` | `VARCHAR(100)` | 是 |  | admcaty名称 |
| `adm_time` | `TIMESTAMP` | 是 |  | adm时间 |
| `dscg_caty_code` | `VARCHAR(32)` | 是 |  | dscgcaty编码 |
| `dscg_caty_name` | `VARCHAR(100)` | 是 |  | dscgcaty名称 |
| `dscg_time` | `TIMESTAMP` | 是 |  | dscg时间 |
| `ipt_days` | `INTEGER` | 是 |  | 住院days |
| `transfer_dept_summary` | `VARCHAR(500)` | 是 |  | transferdept摘要 |
| `dscg_way_code` | `VARCHAR(16)` | 是 |  | dscgway编码 |
| `trt_type_code` | `VARCHAR(16)` | 是 |  | 治疗类别字典码（4401 trt_type） |
| `spga_nurscare_days` | `INTEGER` | 是 |  | 特级护理天数（4401 spga_nurscare_days） |
| `lv1_nurscare_days` | `INTEGER` | 是 |  | 一级护理天数（4401 lv1_nurscare_days） |
| `scd_nurscare_days` | `INTEGER` | 是 |  | 二级护理天数（4401 scd_nurscare_days） |
| `lv3_nurscare_days` | `INTEGER` | 是 |  | 三级护理天数（4401 lv3_nurscare_days） |
| `otp_wm_dise` | `VARCHAR(200)` | 是 |  | 门急诊西医诊断名称（4401 otp_wm_dise） |
| `wm_dise_code` | `VARCHAR(32)` | 是 |  | 门急诊西医诊断编码（4401 wm_dise_code） |
| `otp_tcm_dise` | `VARCHAR(200)` | 是 |  | 门急诊中医诊断名称（4401 otp_tcm_dise） |
| `tcm_dise_code` | `VARCHAR(32)` | 是 |  | 门急诊中医诊断编码（4401 tcm_dise_code） |
| `brn_damg_bfadm_coma_dura` | `VARCHAR(32)` | 是 |  | 入院前颅脑损伤昏迷时长（天/时/分文本，4401 brn_damg_bfadm_coma_dura） |
| `brn_damg_afadm_coma_dura` | `VARCHAR(32)` | 是 |  | 入院后颅脑损伤昏迷时长（天/时/分文本，4401 brn_damg_afadm_coma_dura） |
| `vent_used_dura` | `VARCHAR(32)` | 是 |  | 呼吸机使用时长（天/时/分文本，4401 vent_used_dura） |
| `dept_director_name` | `VARCHAR(50)` | 是 |  | deptdirector名称 |
| `chfdr_name` | `VARCHAR(50)` | 是 |  | chfdr名称 |
| `atddr_name` | `VARCHAR(50)` | 是 |  | atddr名称 |
| `ipt_dr_name` | `VARCHAR(50)` | 是 |  | iptdr名称 |
| `resp_nurs_name` | `VARCHAR(50)` | 是 |  | respnurs名称 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `atddr_practitioner_id` | `BIGINT` | 是 |  | atddr医护人员标识 |
| `clinical_path_code` | `VARCHAR(8)` | 是 |  | 实施临床路径（国标：1中医 2西医 3否；老 inpath） |
| `tcm_prep_code` | `VARCHAR(8)` | 是 |  | 使用医疗机构中药制剂（1是 2否；老 usetczj） |
| `tcm_device_code` | `VARCHAR(8)` | 是 |  | 使用中医诊疗设备（1是 2否；老 usetceq） |
| `tcm_tech_code` | `VARCHAR(8)` | 是 |  | 使用中医诊疗技术（1是 2否；老 usetczl） |
| `syndrome_nurse_code` | `VARCHAR(8)` | 是 |  | 辨证施护（1是 2否；老 isbzsf） |
| `pay_way_code` | `VARCHAR(16)` | 是 |  | 医疗付费方式（原 extension.payWayCode） |
| `health_card_no` | `VARCHAR(64)` | 是 |  | 健康卡号（原 extension.healthCardNo） |
| `age_year` | `INTEGER` | 是 |  | 年龄岁（原 extension.ageYear） |
| `age_month` | `INTEGER` | 是 |  | 不足1周岁月龄（原 extension.ageMonth） |
| `birplc_codes` | `TEXT` | 是 |  | 出生地省市区 codes 斜杠拼接（如 220000/220100/220102） |
| `napl_codes` | `TEXT` | 是 |  | 籍贯省市 codes 斜杠拼接（如 220000/220100） |
| `curr_addr_codes` | `TEXT` | 是 |  | 现住址省市区 codes 斜杠拼接 |
| `curr_addr_detail` | `VARCHAR(500)` | 是 |  | 现住址详细（原 extension.currAddrDetail） |
| `curr_addr_poscode` | `VARCHAR(16)` | 是 |  | 现住址邮编（原 extension.currAddrPoscode） |
| `resd_addr_codes` | `TEXT` | 是 |  | 户口地址省市区 codes 斜杠拼接 |
| `resd_addr_detail` | `VARCHAR(500)` | 是 |  | 户口详细地址（原 extension.resdAddrDetail） |
| `resd_addr_poscode` | `VARCHAR(16)` | 是 |  | 户口邮编（原 extension.resdAddrPoscode） |
| `empr_addr` | `VARCHAR(500)` | 是 |  | 工作单位及地址（原 extension.emprAddr） |
| `empr_tel` | `VARCHAR(32)` | 是 |  | 单位电话（原 extension.emprTel） |
| `empr_poscode` | `VARCHAR(16)` | 是 |  | 单位邮编（原 extension.emprPoscode） |
| `adm_ward` | `VARCHAR(100)` | 是 |  | 入院病区（原 extension.admWard） |
| `adm_bed` | `VARCHAR(32)` | 是 |  | 入院床位（原 extension.admBed） |
| `dscg_ward` | `VARCHAR(100)` | 是 |  | 出院病区（原 extension.dscgWard） |
| `dscg_bed` | `VARCHAR(32)` | 是 |  | 出院床位（原 extension.dscgBed） |
| `drug_allergy_code` | `VARCHAR(8)` | 是 |  | 药物过敏（原 extension.drugAllergyCode） |
| `allergy_drug_name` | `VARCHAR(200)` | 是 |  | 过敏药物（原 extension.allergyDrugName） |
| `pathology_no` | `VARCHAR(64)` | 是 |  | 病理号（原 extension.pathologyNo） |
| `main_diag_cure_code` | `VARCHAR(8)` | 是 |  | 主要诊断治愈好转（原 extension.mainDiagCureCode） |
| `rescue_count` | `INTEGER` | 是 |  | 抢救次数（原 extension.rescueCount） |
| `rescue_success_count` | `INTEGER` | 是 |  | 抢救成功次数（原 extension.rescueSuccessCount） |
| `clinic_path_manage_code` | `VARCHAR(8)` | 是 |  | 临床路径管理（原 extension.clinicPathManageCode；异于中医 clinical_path_code） |
| `diag_match_op_dscg` | `VARCHAR(8)` | 是 |  | 诊断符合门诊与出院（原 extension.diagMatchOpDscg） |
| `diag_match_adm_dscg` | `VARCHAR(8)` | 是 |  | 诊断符合入院与出院（原 extension.diagMatchAdmDscg） |
| `diag_match_pre_post` | `VARCHAR(8)` | 是 |  | 诊断符合术前与术后（原 extension.diagMatchPrePost） |
| `diag_match_clinic_path` | `VARCHAR(8)` | 是 |  | 诊断符合临床与病理（原 extension.diagMatchClinicPath） |
| `diag_match_radio_path` | `VARCHAR(8)` | 是 |  | 诊断符合放射与病理（原 extension.diagMatchRadioPath） |
| `autopsy_code` | `VARCHAR(8)` | 是 |  | 死亡患者尸检（原 extension.autopsyCode） |
| `abo_code` | `VARCHAR(8)` | 是 |  | 血型 ABO（原 extension.aboCode） |
| `rh_code` | `VARCHAR(8)` | 是 |  | Rh（原 extension.rhCode） |
| `train_dr_name` | `VARCHAR(50)` | 是 |  | 进修医师（原 extension.trainDrName） |
| `intn_dr_name` | `VARCHAR(50)` | 是 |  | 实习医师（原 extension.intnDrName） |
| `codr_name` | `VARCHAR(50)` | 是 |  | 编码员（原 extension.codrName） |
| `medcas_qlt_code` | `VARCHAR(8)` | 是 |  | 病案质量（原 extension.medcasQltCode） |
| `qltctrl_date` | `DATE` | 是 |  | 质控日期（原 extension.qltctrlDate） |
| `qltctrl_dr_name` | `VARCHAR(50)` | 是 |  | 质控医师（原 extension.qltctrlDrName） |
| `qltctrl_nurs_name` | `VARCHAR(50)` | 是 |  | 质控护士（原 extension.qltctrlNursName） |
| `acp_medins_name` | `VARCHAR(200)` | 是 |  | 拟接收医院（原 extension.acpMedinsName） |
| `acp_community_name` | `VARCHAR(200)` | 是 |  | 拟接收社区（原 extension.acpCommunityName） |
| `rinp31_flag` | `VARCHAR(8)` | 是 |  | 31天再住院计划（原 extension.rinp31Flag） |
| `rinp31_purpose` | `VARCHAR(500)` | 是 |  | 再住院目的（原 extension.rinp31Purpose） |
| `birplc_name` | `VARCHAR(200)` | 是 |  | 出生地中文地名连续文本（如吉林省长春市南关区；与 birplc_codes 同步由前端写入） |
| `napl_name` | `VARCHAR(200)` | 是 |  | 籍贯中文地名连续文本（如吉林省长春市；与 napl_codes 同步由前端写入） |
| `medfee_sumamt` | `NUMERIC(16, 2)` | 是 |  | 医疗费总额快照（4401 medfee_sumamt）；首次空快照补种或「重新统计」覆盖 |
| `selfpay_amt` | `NUMERIC(16, 2)` | 是 |  | 自付金额快照（4401 selfpay_amt）；首次空快照补种或「重新统计」覆盖 |
| `fee_items_json` | `JSONB` | 是 |  | 费用分项快照（4401 分项键→金额 JSON）；首次空快照补种或「重新统计」覆盖 |

## 备注

数据库外键：

- `case_record_id` → `mrms_case_record.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
