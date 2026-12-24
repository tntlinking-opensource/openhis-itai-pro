# 05 表设计说明目录

本目录是 [05-数据库设计说明](../05-数据库设计说明.md) 的逐表字段说明，由当前仓库 Flyway `CREATE TABLE` 解析生成。

> 共 **259** 张表。再生：`python _gen_from_code.py`
> 不收录院点 `project-*` 脚本，也不收录 `health-dev` 演示种子。
> **表间关联**：[00-表关联关系.md](./00-表关联关系.md)

## 调度（Quartz）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`zxplat_qrtz_blob_triggers`](./zxplat_qrtz_blob_triggers.md) | Quartz BLOB 触发器 | 4 |
| [`zxplat_qrtz_calendars`](./zxplat_qrtz_calendars.md) | Quartz 日历 | 3 |
| [`zxplat_qrtz_cron_triggers`](./zxplat_qrtz_cron_triggers.md) | Quartz Cron 触发器 | 5 |
| [`zxplat_qrtz_fired_triggers`](./zxplat_qrtz_fired_triggers.md) | Quartz 已触发记录 | 13 |
| [`zxplat_qrtz_job_details`](./zxplat_qrtz_job_details.md) | Quartz 作业详情 | 10 |
| [`zxplat_qrtz_job_execution_log`](./zxplat_qrtz_job_execution_log.md) | ZXPlat 扩展：定时任务执行历史（非 Quartz 内置 fired_triggers 替代品） | 13 |
| [`zxplat_qrtz_locks`](./zxplat_qrtz_locks.md) | Quartz 调度锁 | 2 |
| [`zxplat_qrtz_paused_trigger_grps`](./zxplat_qrtz_paused_trigger_grps.md) | Quartz 暂停触发器组 | 2 |
| [`zxplat_qrtz_scheduler_state`](./zxplat_qrtz_scheduler_state.md) | Quartz 调度器状态 | 4 |
| [`zxplat_qrtz_simple_triggers`](./zxplat_qrtz_simple_triggers.md) | Quartz 简单触发器 | 6 |
| [`zxplat_qrtz_triggers`](./zxplat_qrtz_triggers.md) | Quartz 触发器 | 16 |

## 平台

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`zxplat_audit_logs`](./zxplat_audit_logs.md) | 实体变更审计日志 | 10 |
| [`zxplat_framework_runtime_state`](./zxplat_framework_runtime_state.md) | 框架运行时状态 | 14 |
| [`zxplat_menus`](./zxplat_menus.md) | 菜单 | 25 |
| [`zxplat_organization_units`](./zxplat_organization_units.md) | 组织机构单元 | 15 |
| [`zxplat_permission_grants`](./zxplat_permission_grants.md) | 权限授权 | 12 |
| [`zxplat_permissions`](./zxplat_permissions.md) | 权限定义 | 13 |
| [`zxplat_role_claims`](./zxplat_role_claims.md) | 角色声明 | 12 |
| [`zxplat_roles`](./zxplat_roles.md) | 系统角色 | 15 |
| [`zxplat_security_logs`](./zxplat_security_logs.md) | 安全审计日志 | 17 |
| [`zxplat_sequence`](./zxplat_sequence.md) | 业务序号表，按 key 记录当前序号 | 3 |
| [`zxplat_settings`](./zxplat_settings.md) | 系统设置 | 14 |
| [`zxplat_tenants`](./zxplat_tenants.md) | 租户 | 13 |
| [`zxplat_user_claims`](./zxplat_user_claims.md) | 用户声明 | 12 |
| [`zxplat_user_login_session`](./zxplat_user_login_session.md) | 用户登录后的服务端会话：租户 / 医院 / 科室选择（跨重启持久化） | 5 |
| [`zxplat_user_organization_units`](./zxplat_user_organization_units.md) | 用户组织单元关联 | 11 |
| [`zxplat_user_roles`](./zxplat_user_roles.md) | 用户角色关联 | 11 |
| [`zxplat_user_tenants`](./zxplat_user_tenants.md) | 用户租户关联 | 10 |
| [`zxplat_users`](./zxplat_users.md) | 系统用户 | 21 |

## 行政管理（ADM）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`adm_account`](./adm_account.md) | 管理域 account | 23 |
| [`adm_charge_item`](./adm_charge_item.md) | 管理域 charge item | 54 |
| [`adm_charge_item_definition`](./adm_charge_item_definition.md) | 管理域 charge item definition | 21 |
| [`adm_device`](./adm_device.md) | 管理域检验/科室设备台账（合管设备） | 24 |
| [`adm_device_definition`](./adm_device_definition.md) | 管理域 device definition | 57 |
| [`adm_encounter`](./adm_encounter.md) | 管理域 encounter | 34 |
| [`adm_encounter_diagnosis`](./adm_encounter_diagnosis.md) | 管理域 encounter diagnosis | 22 |
| [`adm_encounter_location`](./adm_encounter_location.md) | 管理域 encounter location | 16 |
| [`adm_encounter_participant`](./adm_encounter_participant.md) | 管理域 encounter participant | 16 |
| [`adm_encounter_reason`](./adm_encounter_reason.md) | 管理域 encounter reason | 15 |
| [`adm_episode_of_care`](./adm_episode_of_care.md) | 管理域 episode of care | 20 |
| [`adm_episode_of_care_encounter`](./adm_episode_of_care_encounter.md) | 管理域 episode of care encounter | 14 |
| [`adm_healthcare_service`](./adm_healthcare_service.md) | 管理域 healthcare service | 25 |
| [`adm_invoice`](./adm_invoice.md) | 管理域 invoice | 22 |
| [`adm_location`](./adm_location.md) | 管理域 location | 22 |
| [`adm_location_inventory_opening`](./adm_location_inventory_opening.md) | 库房库存期初关闭态（独立表；仅药库/药房/科室药房） | 14 |
| [`adm_organization`](./adm_organization.md) | 管理域 organization | 28 |
| [`adm_patient`](./adm_patient.md) | 管理域 patient | 46 |
| [`adm_patient_identifier`](./adm_patient_identifier.md) | 管理域 patient identifier | 16 |
| [`adm_pr_assign`](./adm_pr_assign.md) | 管理域 pr assign | 18 |
| [`adm_pr_assign_schedule`](./adm_pr_assign_schedule.md) | 管理域 pr assign schedule | 12 |
| [`adm_pr_assign_service`](./adm_pr_assign_service.md) | 管理域 pr assign service | 12 |
| [`adm_practitioner`](./adm_practitioner.md) | 医务人员主数据 | 35 |
| [`adm_specimen_definition`](./adm_specimen_definition.md) | 管理域 specimen definition | 16 |

## 临床（CLN）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`cln_allergy_intolerance`](./cln_allergy_intolerance.md) | 临床 allergy intolerance | 30 |
| [`cln_condition`](./cln_condition.md) | 临床 condition | 33 |
| [`cln_condition_definition`](./cln_condition_definition.md) | 临床 condition definition | 22 |
| [`cln_diagnostic_report`](./cln_diagnostic_report.md) | PEIS/临床总检 DiagnosticReport 事实（非 LIS/PACS 报告） | 21 |
| [`cln_diagnostic_report_catalog`](./cln_diagnostic_report_catalog.md) | 多模块 DiagnosticReport 读侧目录 | 24 |
| [`cln_observation`](./cln_observation.md) | 临床观察实例（体检小项/分科结论/LIS 投影） | 24 |
| [`cln_observation_definition`](./cln_observation_definition.md) | 临床观察项目录（体检小项/分科结论 OD） | 17 |
| [`cln_procedure`](./cln_procedure.md) | 临床 procedure | 45 |
| [`cln_procedure_definition`](./cln_procedure_definition.md) | 手术操作定义目录（国临/医保对照） | 23 |
| [`cln_procedure_performer`](./cln_procedure_performer.md) | 临床 procedure performer | 16 |

## 财务（FIN）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`fin_cashier_settlement`](./fin_cashier_settlement.md) | 收费员交账头表（交账批次；审批流） | 24 |
| [`fin_contract`](./fin_contract.md) | 财务 contract | 32 |
| [`fin_payment_rec_detail`](./fin_payment_rec_detail.md) | 财务 payment rec detail | 26 |
| [`fin_payment_rec_static`](./fin_payment_rec_static.md) | 财务 payment rec static | 16 |
| [`fin_payment_reconciliation`](./fin_payment_reconciliation.md) | 财务 payment reconciliation | 34 |
| [`fin_payment_yb_settlement`](./fin_payment_yb_settlement.md) | 支付流水关联的医保正式结算凭证（一行一个 setl_id） | 16 |

## 药品（MED）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`med_medication_definition`](./med_medication_definition.md) | 药品 medication definition | 85 |
| [`med_medication_dispense`](./med_medication_dispense.md) | 药品 medication dispense | 45 |
| [`med_medication_request`](./med_medication_request.md) | 药品 medication request | 83 |

## 工作流与供应（WKF）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`wkf_activity_definition`](./wkf_activity_definition.md) | 工作流 activity definition | 40 |
| [`wkf_activity_definition_children`](./wkf_activity_definition_children.md) | 工作流 activity definition children | 14 |
| [`wkf_appointment_queue`](./wkf_appointment_queue.md) | 预约与候诊队列（FHIR Appointment 语义） | 37 |
| [`wkf_device_dispense`](./wkf_device_dispense.md) | 工作流 device dispense | 39 |
| [`wkf_device_request`](./wkf_device_request.md) | 工作流 device request | 58 |
| [`wkf_inventory_item`](./wkf_inventory_item.md) | 工作流 inventory item | 30 |
| [`wkf_schedule`](./wkf_schedule.md) | 号源日程（FHIR Schedule 语义） | 25 |
| [`wkf_schedule_actor`](./wkf_schedule_actor.md) | 日程参与者（医师/诊室/设备等） | 14 |
| [`wkf_schedule_identifier`](./wkf_schedule_identifier.md) | 日程外部标识（FHIR Identifier 语义） | 14 |
| [`wkf_service_request`](./wkf_service_request.md) | 工作流 service request | 69 |
| [`wkf_service_request_detail`](./wkf_service_request_detail.md) | 工作流 service request detail | 14 |
| [`wkf_slot`](./wkf_slot.md) | 号源时段（FHIR Slot 语义） | 23 |
| [`wkf_slot_identifier`](./wkf_slot_identifier.md) | 号源时段外部标识（FHIR Identifier 语义） | 14 |
| [`wkf_supply_delivery`](./wkf_supply_delivery.md) | 工作流 supply delivery | 29 |
| [`wkf_supply_request`](./wkf_supply_request.md) | 工作流 supply request | 47 |

## 术语（TER）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`ter_code_system`](./ter_code_system.md) | 编码系统 | 14 |
| [`ter_concept`](./ter_concept.md) | 编码概念 | 19 |

## 自定义（CUS）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`cus_activity_execution_location`](./cus_activity_execution_location.md) | 自定义 activity execution location（开立科室→执行科室规则） | 21 |
| [`cus_activity_observation_link`](./cus_activity_observation_link.md) | 体检项目 AD ↔ 小项 OD 绑定 | 15 |
| [`cus_charge_discount_config`](./cus_charge_discount_config.md) | 收费折扣配置：命名套餐+四种方案+大类/单项；仅 ACTIVE 可用；编辑=停用后新增 | 21 |
| [`cus_charge_item_auto_gen`](./cus_charge_item_auto_gen.md) | 自定义 charge item auto gen | 22 |
| [`cus_condition_template`](./cus_condition_template.md) | 自定义 condition template | 15 |
| [`cus_encounter_history`](./cus_encounter_history.md) | 自定义 encounter history | 19 |
| [`cus_frequency`](./cus_frequency.md) | 自定义 frequency | 24 |
| [`cus_order_template`](./cus_order_template.md) | 自定义 order template | 23 |
| [`cus_order_template_line`](./cus_order_template_line.md) | 自定义 order template line | 27 |
| [`cus_prescription_review`](./cus_prescription_review.md) | 处方点评（门诊方级；有效行一对一） | 18 |
| [`cus_price_adjustment`](./cus_price_adjustment.md) | 调价单项目行（同 bus_no 多行） | 25 |
| [`cus_price_adjustment_detail`](./cus_price_adjustment_detail.md) | 调价批号明细（提交时快照盈亏） | 18 |
| [`cus_service_device_template`](./cus_service_device_template.md) | 自定义 service device template | 19 |
| [`cus_service_location_template`](./cus_service_location_template.md) | 自定义 service location template | 22 |
| [`cus_specimen_tube_merge`](./cus_specimen_tube_merge.md) | 标本合管配置（设备下多组；同组检验合管，不同组不合管；每组各自耗材/采血费；检验项目跨设备与跨组唯一） | 17 |
| [`cus_supplier`](./cus_supplier.md) | 自定义 supplier | 26 |
| [`cus_terminology_code_mapping`](./cus_terminology_code_mapping.md) | 自定义 terminology code mapping | 15 |
| [`cus_trace_number`](./cus_trace_number.md) | 追溯码主档（DM-CUS-010） | 18 |
| [`cus_trace_number_record`](./cus_trace_number_record.md) | 追溯码记录 TraceNumberRecord（只 INSERT，DM-CUS-010） | 23 |

## 病案（MRMS）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`mrms_borrow_request`](./mrms_borrow_request.md) | 病案借阅复印申请 | 25 |
| [`mrms_case_record`](./mrms_case_record.md) | mrms病案记录 | 38 |
| [`mrms_case_record_homepage`](./mrms_case_record_homepage.md) | mrms病案记录首页 | 112 |
| [`mrms_homepage_bld`](./mrms_homepage_bld.md) | 病案首页输血行（4101A bldinfo；对齐老 IN_HOS_BLDINFO） | 15 |
| [`mrms_homepage_diagnosis`](./mrms_homepage_diagnosis.md) | mrms首页诊断 | 23 |
| [`mrms_homepage_edit_application`](./mrms_homepage_edit_application.md) | 病案首页编辑申请（MRMS 域；与 EMR 文书编辑申请分表） | 24 |
| [`mrms_homepage_icu`](./mrms_homepage_icu.md) | 病案首页重症监护行（4101A icuinfo / 4401 icuinfo） | 16 |
| [`mrms_homepage_procedure`](./mrms_homepage_procedure.md) | mrms首页处置 | 33 |
| [`mrms_medcasno_sequence`](./mrms_medcasno_sequence.md) | mrms病案号年度序号（后四位按年递增） | 11 |
| [`mrms_overdue_notify_log`](./mrms_overdue_notify_log.md) | 逾期通知幂等日志 | 12 |
| [`mrms_qc_defect`](./mrms_qc_defect.md) | 病案质控缺陷 | 17 |
| [`mrms_qc_rule`](./mrms_qc_rule.md) | 病案质控规则 | 15 |
| [`mrms_qc_run`](./mrms_qc_run.md) | 病案质控执行批次 | 15 |
| [`mrms_required_doc_type`](./mrms_required_doc_type.md) | 必写文书类型配置 | 12 |
| [`mrms_upload_log`](./mrms_upload_log.md) | 4401 病案首页上传日志 | 19 |

## 打印（PRT）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`prt_print_binding`](./prt_print_binding.md) | 业务场景模板绑定 PrintBinding | 14 |
| [`prt_print_event_log`](./prt_print_event_log.md) | 打印审计日志 PrintLog | 24 |
| [`prt_template`](./prt_template.md) | 画布打印模板 PrintTemplate | 18 |

## 体检（PEIS）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`peis_auto_express`](./peis_auto_express.md) | PEIS 自动诊断/危急值表达式规则 | 16 |
| [`peis_common_result`](./peis_common_result.md) | 分科常见结果模板 | 18 |
| [`peis_config`](./peis_config.md) | PEIS 模块 KV 参数（对齐 lis_config） | 13 |
| [`peis_contract_type`](./peis_contract_type.md) | 团检合同类型字典（号源分池维度；booking 只读） | 14 |
| [`peis_encounter_ext`](./peis_encounter_ext.md) | Encounter(PE) 体检扩展（个检/团检） | 21 |
| [`peis_group_batch`](./peis_group_batch.md) | — | 17 |
| [`peis_group_batch_package`](./peis_group_batch_package.md) | 体检分组可选套餐（须 ⊆ 合同套餐池） | 13 |
| [`peis_group_company`](./peis_group_company.md) | — | 16 |
| [`peis_group_contract`](./peis_group_contract.md) | — | 19 |
| [`peis_group_contract_package`](./peis_group_contract_package.md) | 团检合同可选套餐（一个合同可绑多个套餐） | 13 |
| [`peis_group_roster`](./peis_group_roster.md) | — | 25 |
| [`peis_group_roster_package`](./peis_group_roster_package.md) | 名册可选套餐（须 ⊆ 所属分组套餐） | 13 |
| [`peis_patient_health_archive`](./peis_patient_health_archive.md) | 体检健康档案（既往史/习惯等） | 18 |
| [`peis_recheck_task`](./peis_recheck_task.md) | 体检复查任务（Peis 04 §4.5 方案 A 本地 Task 语义，待 WKF Task 迁入） | 18 |
| [`peis_report_grant_ext`](./peis_report_grant_ext.md) | 体检报告发放/签收扩展（1:1 DiagnosticReport） | 15 |
| [`peis_service_request_ext`](./peis_service_request_ext.md) | 体检 ServiceRequest 执行/外发扩展（无 barcode，D6） | 18 |

## 预约（BKG）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`bkg_bed_reservation_ext`](./bkg_bed_reservation_ext.md) | 床位预约扩展：关联 Appointment，不占用 Slot | 16 |
| [`bkg_calendar_exception`](./bkg_calendar_exception.md) | T3 日历例外（07 §5.4） | 17 |
| [`bkg_channel_config`](./bkg_channel_config.md) | 预约渠道：窗口、APP、第三方等配额与通知模板 | 16 |
| [`bkg_diagnostic_resource_map`](./bkg_diagnostic_resource_map.md) | 医技预约：检查项目与 Schedule/设备/诊室映射 | 18 |
| [`bkg_group_checkup_batch`](./bkg_group_checkup_batch.md) | 团检批次：日期、容量、关联 Schedule | 20 |
| [`bkg_group_checkup_org`](./bkg_group_checkup_org.md) | 团检签约单位 | 16 |
| [`bkg_group_checkup_roster`](./bkg_group_checkup_roster.md) | 团检人员名单及预约状态 | 19 |
| [`bkg_hc_day_plan`](./bkg_hc_day_plan.md) | 体检号源日计划 | 14 |
| [`bkg_hc_day_slot`](./bkg_hc_day_slot.md) | 日时段配额：类型×校区分池；capacity=0 不可约 | 20 |
| [`bkg_hc_day_type`](./bkg_hc_day_type.md) | 日开放合同类型（含散客 WALK_IN） | 12 |
| [`bkg_hc_slot_template`](./bkg_hc_slot_template.md) | 体检号源时段模板（按机构记住上次配置） | 19 |
| [`bkg_health_check_booking_ext`](./bkg_health_check_booking_ext.md) | 体检预约扩展：套餐快照、金额 | 19 |
| [`bkg_health_check_package`](./bkg_health_check_package.md) | 体检套餐定义（个检/团检共用） | 18 |
| [`bkg_health_check_package_item`](./bkg_health_check_package_item.md) | 体检套餐检查项目明细 | 15 |
| [`bkg_queue_display_config`](./bkg_queue_display_config.md) | 候诊叫号大屏：刷新间隔、语音播报 | 15 |
| [`bkg_registration_policy`](./bkg_registration_policy.md) | 挂号衔接策略：现场取号、取消处置、医师变更等 | 15 |
| [`bkg_release_policy`](./bkg_release_policy.md) | 放号策略：提前天数、时段粒度、每段容量、渠道配额 | 17 |
| [`bkg_resource_profile`](./bkg_resource_profile.md) | 预约资源扩展画像（医师/设备/诊室等 JSON 属性） | 15 |
| [`bkg_schedule_change_policy`](./bkg_schedule_change_policy.md) | 停诊与预约处置院点策略（07 §4.2） | 21 |
| [`bkg_schedule_template`](./bkg_schedule_template.md) | T2 排班日模板（07 §5.3） | 24 |
| [`bkg_slot_provision_template`](./bkg_slot_provision_template.md) | T1 放号时段模板（07 §5.2） | 15 |
| [`bkg_stop_clinic_slot_freeze`](./bkg_stop_clinic_slot_freeze.md) | 停诊预览期间源号源冻结（防并发新约） | 14 |
| [`bkg_waitlist_entry`](./bkg_waitlist_entry.md) | 号源候补队列：满号时不占 slot，释放后按序号提升 | 18 |
| [`bkg_week_schedule_template`](./bkg_week_schedule_template.md) | TW 周排班模板（07 §5.3b / §5.7） | 18 |
| [`bkg_week_schedule_template_item`](./bkg_week_schedule_template_item.md) | TW 明细：weekday → T2 日模板 | 15 |

## 电子病历（EMR）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`emr_document`](./emr_document.md) | 电子病历 document | 23 |
| [`emr_document_data_item_index`](./emr_document_data_item_index.md) | 电子病历 document data item index | 12 |
| [`emr_document_edit_application`](./emr_document_edit_application.md) | 文书编辑申请（EMR 域；与病案首页编辑申请分表） | 25 |
| [`emr_document_type`](./emr_document_type.md) | 电子病历 document type | 15 |
| [`emr_document_version`](./emr_document_version.md) | 电子病历 document version | 12 |
| [`emr_metadata_field_def`](./emr_metadata_field_def.md) | 电子病历 metadata field def | 22 |
| [`emr_template`](./emr_template.md) | 电子病历 template | 20 |

## 医保（YB）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`yb_catalog_download_cursor`](./yb_catalog_download_cursor.md) | 医保目录下载游标历史（每次成功入库追加一行，取最新一条为下次 1301 起点） | 15 |
| [`yb_catalog_notice_apply_log`](./yb_catalog_notice_apply_log.md) | 医保文件通知-应用审计 | 19 |
| [`yb_catalog_notice_compliance_report`](./yb_catalog_notice_compliance_report.md) | 医保文件通知-合规校验报告（覆盖最新语义由查询取 ran_at 最大） | 16 |
| [`yb_catalog_notice_doc`](./yb_catalog_notice_doc.md) | 医保文件通知-文件头 | 28 |
| [`yb_catalog_notice_line`](./yb_catalog_notice_line.md) | 医保文件通知-明细行 | 31 |
| [`yb_catalog_notice_todo`](./yb_catalog_notice_todo.md) | 医保文件通知-首页催办待办 | 20 |
| [`yb_catalog_upload_record`](./yb_catalog_upload_record.md) | 医保 catalog upload record | 22 |
| [`yb_clear_apply`](./yb_clear_apply.md) | 医保 clear apply | 23 |
| [`yb_clinic_fee_upload`](./yb_clinic_fee_upload.md) | 2204 门诊费用上传及平台分割结果 | 28 |
| [`yb_clinic_pre_settle`](./yb_clinic_pre_settle.md) | 2206 预结算快照（按 chrg_bchno） | 38 |
| [`yb_detail_audit_feedback`](./yb_detail_audit_feedback.md) | 明细审核 3103 反馈行 | 16 |
| [`yb_detail_audit_hit`](./yb_detail_audit_hit.md) | 明细审核违规头（3101 result 行） | 26 |
| [`yb_detail_audit_hit_line`](./yb_detail_audit_hit_line.md) | 明细审核违规明细（judge_result_detail_dtos） | 15 |
| [`yb_elep_prescription`](./yb_elep_prescription.md) | 医保电子处方处方 | 47 |
| [`yb_elep_prescription_snapshot`](./yb_elep_prescription_snapshot.md) | 医保电子处方处方快照 | 15 |
| [`yb_elep_upload_log`](./yb_elep_upload_log.md) | 医保电子处方上传日志 | 15 |
| [`yb_encounter_platform_map`](./yb_encounter_platform_map.md) | 医保 encounter platform map | 15 |
| [`yb_inpatient_fee_upload`](./yb_inpatient_fee_upload.md) | 医保 inpatient fee upload | 26 |
| [`yb_inpatient_pre_settle`](./yb_inpatient_pre_settle.md) | 医保 inpatient pre settle | 39 |
| [`yb_institution_catalog_match`](./yb_institution_catalog_match.md) | 医保1317医药机构目录匹配本地镜像 | 30 |
| [`yb_inv_upload`](./yb_inv_upload.md) | 医保 inv upload | 27 |
| [`yb_inv_upload_trace`](./yb_inv_upload_trace.md) | 医保 inv upload trace | 12 |
| [`yb_invoke_log`](./yb_invoke_log.md) | 医保平台网关调用日志 | 24 |
| [`yb_national_catalog_item`](./yb_national_catalog_item.md) | 医保 national catalog item | 32 |
| [`yb_national_catalog_notice_overlay`](./yb_national_catalog_notice_overlay.md) | 国家目录通知叠加（不改 13xx 镜像主列） | 18 |
| [`yb_person_cache`](./yb_person_cache.md) | 医保 person cache | 19 |
| [`yb_platform_dict_item`](./yb_platform_dict_item.md) | 1901 平台字典镜像（医保区划 INSUPLC_ADMDVS 等） | 20 |
| [`yb_platform_dict_sync_log`](./yb_platform_dict_sync_log.md) | 1901 字典手动同步日志 | 20 |
| [`yb_pub_sign`](./yb_pub_sign.md) | 医保 pub sign | 19 |
| [`yb_recon_daily`](./yb_recon_daily.md) | 医保 recon daily | 22 |
| [`yb_recon_detail`](./yb_recon_detail.md) | 医保 recon detail | 24 |
| [`yb_service_project_map`](./yb_service_project_map.md) | 01* 物价项目码与国家目录编码映射 | 15 |
| [`yb_settlement_correction`](./yb_settlement_correction.md) | 2601 冲正交易审计凭证 | 16 |
| [`yb_settlement_fund_detail`](./yb_settlement_fund_detail.md) | 2207/2304 setldetail 基金分项明细 | 16 |
| [`yb_settlement_record`](./yb_settlement_record.md) | 医保 settlement record | 59 |
| [`yb_settlement_reversal`](./yb_settlement_reversal.md) | 医保结算reversal | 21 |
| [`yb_wi_encounter_anchor`](./yb_wi_encounter_anchor.md) | — | 21 |
| [`yb_wi_invoke_session`](./yb_wi_invoke_session.md) | — | 17 |
| [`yb_wi_pre_settle`](./yb_wi_pre_settle.md) | — | 22 |
| [`yb_wi_recon_daily`](./yb_wi_recon_daily.md) | — | 26 |

## 检验（LIS）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`lis_work_item`](./lis_work_item.md) | 检验工单（标本物理粒度） | 16 |
| [`lis_work_item_order`](./lis_work_item_order.md) | 检验工单并管明细 | 16 |

## 影像（PACS）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`pacs_device`](./pacs_device.md) | 检查设备台账 | 17 |
| [`pacs_diagnostic_report`](./pacs_diagnostic_report.md) | 检查报告聚合根 | 24 |
| [`pacs_imaging_study`](./pacs_imaging_study.md) | DICOM Study 索引聚合根 | 14 |
| [`pacs_integration_log`](./pacs_integration_log.md) | PACS 集成接口日志 | 17 |
| [`pacs_media`](./pacs_media.md) | 关键图/截图对象键索引 | 13 |
| [`pacs_modality_capability`](./pacs_modality_capability.md) | 模态能力配置 | 13 |
| [`pacs_report_template`](./pacs_report_template.md) | 检查报告正文模板 | 16 |
| [`pacs_viewer_endpoint`](./pacs_viewer_endpoint.md) | 阅片根地址配置 | 13 |
| [`pacs_work_item`](./pacs_work_item.md) | 检查工单聚合根 | 21 |
| [`pacs_work_item_order`](./pacs_work_item_order.md) | 检查工单医嘱关联 | 15 |

## 校务（Campus）

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`cmp_archive_change_log`](./cmp_archive_change_log.md) | 学生/教职工档案字段级变更 | 17 |
| [`cmp_archive_transfer`](./cmp_archive_transfer.md) | 学生转院/教职工调岗记录（查看时间线） | 25 |
| [`cmp_campus_college`](./cmp_campus_college.md) | 学院/部主数据（替代 peis_company_college） | 18 |
| [`cmp_campus_department`](./cmp_campus_department.md) | 教职工部门/单位（非临床科室） | 19 |
| [`cmp_campus_site`](./cmp_campus_site.md) | 校区主数据 | 19 |
| [`cmp_gf_charge_ratio`](./cmp_gf_charge_ratio.md) | — | 16 |
| [`cmp_gf_charge_ratio_item`](./cmp_gf_charge_ratio_item.md) | — | 16 |
| [`cmp_gf_free_percent`](./cmp_gf_free_percent.md) | — | 14 |
| [`cmp_gf_ratio_request`](./cmp_gf_ratio_request.md) | 公费比例调整申请（按收费模式分存） | 22 |
| [`cmp_gf_switch`](./cmp_gf_switch.md) | — | 13 |
| [`cmp_patient_staff`](./cmp_patient_staff.md) | 教职工档案（工号主键；医疗证可空） | 27 |
| [`cmp_patient_student`](./cmp_patient_student.md) | 学生学籍档案（Campus 真源；非 adm_patient_student） | 42 |
| [`cmp_pe_profile`](./cmp_pe_profile.md) | 公费资格档案 | 22 |

## 电子票据

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`einv_boss_amount_adjust_log`](./einv_boss_amount_adjust_log.md) | einvBoss金额adjust日志 | 9 |
| [`einv_boss_document`](./einv_boss_document.md) | einvBoss文档 | 38 |
| [`einv_boss_invoke_log`](./einv_boss_invoke_log.md) | einvBossinvoke日志 | 10 |
| [`einv_boss_issue_task`](./einv_boss_issue_task.md) | einv_boss_issue_task | 17 |
| [`einv_boss_line`](./einv_boss_line.md) | einvBoss行 | 25 |
| [`einv_charge_contrast`](./einv_charge_contrast.md) | einv收费对照 | 13 |

## 银联 BPC

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`upc_bpc_order`](./upc_bpc_order.md) | upc_bpc_order | 23 |

## 码上放心

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`msfx_supplier_map`](./msfx_supplier_map.md) | HIS 供应商与码上放心企业对照 | 15 |
| [`msfx_upload_attempt`](./msfx_upload_attempt.md) | — | 17 |
| [`msfx_upload_record`](./msfx_upload_record.md) | — | 28 |
| [`msfx_upstream_import`](./msfx_upstream_import.md) | — | 24 |

## 小程序

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`map_patient_binding`](./map_patient_binding.md) | 微信账号 ↔ 就诊人绑定 | 18 |
| [`map_practitioner_binding`](./map_practitioner_binding.md) | 微信账号 ↔ 医疗参与者绑定 | 16 |
| [`map_session`](./map_session.md) | 小程序登录会话 | 16 |
| [`map_wechat_account`](./map_wechat_account.md) | 小程序微信账号（openid 唯一落点） | 14 |

## 诊断与体征

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`dia_body_structure`](./dia_body_structure.md) | 诊断 body structure | 16 |
| [`dia_vital_sign`](./dia_vital_sign.md) | 生命体征/护理测量单据主表（DM-DIA-002 v2.1） | 19 |
| [`dia_vital_sign_detail`](./dia_vital_sign_detail.md) | 生命体征/护理测量明细（通用字典项行） | 16 |

## 单据快照

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`doc_inventory_item_snapshot`](./doc_inventory_item_snapshot.md) | 库存明细快照静表（DM-DOC-001） | 43 |

## 库存锁定

| 表名 | 说明 | 字段数 |
|------|------|--------|
| [`inventory_lock`](./inventory_lock.md) | 库存锁定 | 15 |
