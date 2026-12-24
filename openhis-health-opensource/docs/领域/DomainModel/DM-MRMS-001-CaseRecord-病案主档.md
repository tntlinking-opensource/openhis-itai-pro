# DM-MRMS-001 CaseRecord 病案主档

> **限界上下文**：病案管理（MRMS）  
> **聚合类型**：实体聚合（主档 + 首页 + 子表）  
> **版本**：v1.0

## 1. 概述

### 1.1 业务定义

病案主档（CaseRecord）表示一次住院就诊（Encounter）对应的**病案生命周期锚点**：建档、首页编辑、提交/接收/退回、质控、归档。与 Encounter **1:1**（`tenant_id + encounter_id` 唯一）。

### 1.2 核心职责

| 职责 | 说明 |
| --- | --- |
| 生命周期 | 草稿 → 提交 → 接收 → 质控 → 归档（可退回） |
| 首页关联 | 懒创建 `CaseRecordHomepage`；归档时冻结 |
| 列表冗余 | 主档冗余姓名、科室、出院时间等供检索 |
| 病案号 | 租户内唯一 `medcasno`（建档即发号）；`CR`+yyMM+4 位年流水；取消入院（登记侧门禁通过）一律清号回收尖端 |
| 跨域读侧 | 首页自动取值直注入 health `*QueryService` |

### 1.3 不变量

1. `tenant_id + encounter_id`（`is_deleted=false`）唯一。
2. `medcasno` 非空时租户内唯一；建档（入院 bootstrap）即发号；取消入院（登记侧已过余额/费用/医嘱门禁）时一律清号软删并回收流水尖端，不区分是否保存过首页。
3. `status=archived` → 首页 `frozen=true`。
4. 仅 `draft` / `returned` 允许医生编辑首页。

## 2. 聚合根与持久化形态

**持久化形态**：主表 + 子表

| 表 | 说明 |
| --- | --- |
| `mrms_case_record` | 病案主档 + 列表冗余字段 |
| `mrms_medcasno_sequence` | 病案号发号 |
| `mrms_case_record_homepage` | 首页标量 + `field_sources_json`；中医信息五列（`clinical_path_code` 等，中医院启用） |
| `mrms_homepage_diagnosis` | 诊断行 |
| `mrms_homepage_procedure` | 手术行 |
| `mrms_homepage_icu` | 重症监护行（4101A `icuinfo` / 4401 `icuinfo`） |
| `mrms_homepage_bld` | 输血行（4101A `bldinfo`） |

**聚合根标识**：`CaseRecordId`（雪花 ID）

## 3. 状态机

```
[—] ──createIfAbsent──> [DRAFT]
[DRAFT/RETURNED] ──submit──> [SUBMITTED]
[SUBMITTED] ──receive──> [RECEIVED]
[SUBMITTED/RECEIVED] ──return──> [RETURNED]
[RECEIVED] ──startQc──> [QCING]        （Wave 2）
[QCING] ──archive──> [ARCHIVED]
[ARCHIVED] ──unarchive──> [RECEIVED]   （Wave 3）
```

| 状态 | code | 说明 |
| --- | --- | --- |
| 草稿 | `draft` | 可编辑首页 |
| 已提交 | `submitted` | 待病案室接收 |
| 已退回 | `returned` | 退回医生修改 |
| 已接收 | `received` | 病案室已接收 |
| 质控中 | `qcing` | Wave 2 |
| 已归档 | `archived` | 首页冻结 |

## 4. 领域服务

| 类 | 职责 |
| --- | --- |
| `CaseRecordDomainService` | 建档即发号、bootstrap、首页保存、取消入院回收病案号、状态迁移、提交、摘要冗余 |
| `CaseRecordHomepageDomainService` | 首页保存、冻结、自动取值合并写侧 |
| `CaseRecordAutoFillQueryService` | 首页自动取值只读（跨聚合 QueryService） |
| `CaseRecordQueryService` | 列表分页读侧（返回 QueryModel） |
| `MedcasnoGenerator` | `CR`+yyMM+4 位年流水；倒序对齐主档最大值 + 年度序列行锁；`releaseIfTip` 回收尖端 |

## 5. 领域事件

包路径：`domain.share.events.mrms.caserecord`

| 事件 | 触发 |
| --- | --- |
| `CaseRecordCreatedEvent` | 建档 |
| `CaseRecordSubmittedEvent` | 提交 |
| `CaseRecordReceivedEvent` | 接收 |
| `CaseRecordReturnedEvent` | 退回 |
| `CaseRecordArchivedEvent` | 归档 |

## 6. 读侧 QueryModel

| 类 | 用途 |
| --- | --- |
| `CaseRecordPageQuery` | 列表分页入参 |
| `CaseRecordListItemQueryModel` | 列表行投影 |
| `vo/*Snapshot` | 自动取值中间结构（非 QueryModel） |

## 7. 关联文档

- [MrmsAppService/01-概要设计.md](../../../../应用/zxplat-application/MrmsAppService/01-概要设计.md)
- [模块化开发规范.md §7](../01-架构/模块化开发规范.md)

<!-- MODE-B-METHOD-INVENTORY 2026-09-23 -->

## 附录 · 模式 B 已实现方法清单（2026-09-23）

> 自 zxplat-domain 对应 *DomainService / *QueryService 抽取 public 方法名，用于关闭方法白名单 DOC-DRIFT。细规仍以正文 §6 与源码为准；本表不替代九章成稿。

### DomainService：`CaseRecordDomainService`

| 方法 |
|------|
| `createIfAbsent` |
| `bootstrapIfAbsent` |
| `requireById` |
| `findByEncounterId` |
| `listByEncounterIds` |
| `saveHomepage` |
| `releaseUnusedOnAdmissionCancelled` |
| `refreshAutoFill` |
| `submit` |
| `transition` |
| `refreshSummary` |
| `ensureArchivedAndFrozenForUpload` |

<!-- MODE-B 2026-11-28：病案号建档即发号；取消入院一律回收尖端（废 homepage_saved_once）；登记 IF-IP-REG-03 主触发 bootstrap；落点 CaseRecordDomainService / MedcasnoGenerator / InpatientRegistrationAppService；Flyway V22→V23 DROP -->

### DomainService：`CaseRecordHomepageDomainService`

| 方法 |
|------|
| `ensureHomepage` |
| `findOptionalByCaseRecordId` |
| `requireExistingByCaseRecordId` |
| `save` |
| `mergeAutoFillFromHis` |
| `hasFeeSnapshot` |
| `readFeeSnapshot` |
| `refreshFeeSnapshot` |
| `ensureFeeSnapshotSeeded` |
| `fillMissingSelfpayAmt` |
| `listDiagnoses` |
| `listProcedures` |
| `listIcus` |
| `listBlds` |
| `freeze` |
| `unfreeze` |

<!-- MODE-B 2026-10-14：首页 ICU/输血子表；DomainService listIcus/listBlds + save 全量 replace；Flyway V11 -->

### QueryService：`CaseRecordOverdueQueryService`

| 方法 |
|------|
| `findSubmitOverdue` |
| `findArchiveOverdue` |

### QueryService：`CaseRecordQueryService`

| 方法 |
|------|
| `mapByEncounterIds` |
| `listDraftByEncounterIds` |
| `mapHomepageAdmissionDischargeDiagnosisByEncounterIds` |
| `queryPage` |
| `queryUploadPage` |
| `findOptionalByMedcasno` |

<!-- MODE-B 2026-11-05：mapHomepageAdmissionDischargeDiagnosisByEncounterIds — AS-RPT-010 入出明细诊断列优先首页 admission_main/discharge_main；落点 CaseRecordQueryService + HomepageDiagnosisRepository#findByCaseRecordIdInAndIsDeletedFalse -->
<!-- MODE-B 2026-11-24：mapHomepageAdmissionDischargeDiagnosisByEncounterIds 增消费方 — 病案首页/住院病例查询列表「出院诊断」mainDiagName 取 discharge_main（禁止 AdmissionPrimaryDiagnosisAssembler 入院快照）；落点 MrmsCaseRecordHomepageAppService / MrmsInpatientEmrQueryAppService + CaseRecordListMapper / InpatientEmrListMapper -->

<!-- MODE-B 2026-09-29：首页手术/麻醉时间窗 BR-MRMS-HP-PR-007/008；落点 MrmsCaseRecordHomepageAppService#assertProcedureTimesWithinStay -->
<!-- MODE-B 2026-10-19：手术子表空表不挡 HIS 带入；打开页空手术强制 softRefresh；listProcedures 回落 nestedAnesthesiaPrescriptionNo(AA) 抬头（方式/医师/起止）；落点 CaseRecordHomepageDomainService#mergeProcedureSection、MrmsCaseRecordHomepageAppService#shouldSoftRefreshProcedureOnOpen、CaseRecordAutoFillSupport#listProcedures -->
<!-- MODE-B 2026-10-26：BR-MRMS-HP-DIAG-001 — mergeDiagnosisSection 仅子表全量替换才 return true→diagnoses=auto；门急诊四标量带入不得解除 diagnoses=manual（防打开页软刷冲掉人工出院诊断）；落点 CaseRecordHomepageDomainService#mergeDiagnosisSection / #mergeAutoFillFromHis -->
<!-- MODE-B 2026-10-27：BR-MRMS-HP-DIAG-002 — 首页诊断带入/回显按目录原码原名，禁止 resolveClinicalPresentation 医保→国临展示映射叠影；落点 CaseRecordAutoFillSupport#toDiagnosisSnapshot / #resolveOtpDiagCandidate、HomepageMapper#toDiagnosisDtos -->
<!-- MODE-B 2026-10-31c：BR-MRMS-HP-DIAG-003 — 打开页软刷：诊断/手术子表已有有效内容时禁止再整表软删+插入（叠双份根因）；仅空壳或 force 导入才替换；无类型码行在已有入院分型时不再默认归出院；落点 CaseRecordHomepageDomainService#mergeDiagnosisSection/#mergeProcedureSection、CaseRecordAutoFillSupport#matchesScope -->
<!-- MODE-B 2026-11-04：BR-MRMS-HP-DIAG-003 补强 — 已叠「同类型+同编码」（手术：同码+同名+同术日）时只就地软删多余行（保留最早），禁止再整表替换自愈（并发打开会再次叠双份）；落点 #collapseDuplicateHomepageDiagnoses / #collapseDuplicateHomepageProcedures -->
<!-- MODE-B 2026-10-20：loadPage 每次进入未冻结首页调用 refreshFeeSnapshot 覆盖费用快照（与页内「重新统计」同口径）；ensureFeeSnapshotSeeded 仅保留给保存后/PDF/上报空快照补种；落点 MrmsCaseRecordHomepageAppService#loadPage、CaseRecordHomepageDomainService#refreshFeeSnapshot -->
<!-- MODE-B 2026-10-22：sumFeeSummary 已再结成功时只认最近一次正向出院支付 charge_item_ids；medfee 与分项同源父行合计；反结待重结回落待结算+已结算去链；自付只取最近一次正向出院 SUCCESS；对齐 AS-IP-NUR-006 BR-IP-CDT-023 / DM-FIN-002 §6.2.2b -->
<!-- MODE-B 2026-11-17：BR-MRMS-HP-FEE-001 — sumFeeSummary 累加后抬升 rgtrt_trt_fee ≥ anst_fee+rgtrt_fee（纸表「其中」父项；目录常落 12/13）；落点 CaseRecordAutoFillSupport#applySurgicalTrtFeeParentFloor / MrmsConstants#resolveSurgicalTrtFee；卫统/HQMS 出站同口径再兜旧快照 -->
<!-- MODE-B 2026-11-24：BR-MRMS-HP-FEE-002 — 西药父项幂等抬升：wm&lt;abtl 则 wm+abtl（对齐费用清单）；wm≥abtl 保持（禁 353+186=539）；落点 MrmsConstants#resolveWmFee / applyWmFeeParentFloor；读侧与出站同口径 -->
<!-- MODE-B 2026-10-23：首页人口学/附页枚举改国标纸表落库（婚姻/付费/过敏/尸检/ABO）；字段口径见 SDD §4；4401 CaseRecord4401Mapper 出站映医保 -->
<!-- MODE-B 2026-10-24：首页保存期业务必填 BR-MRMS-HP-FILL-001～004（门急诊西/中医、诊断病情、待出院轨出院主诊、手术级别/切口愈合/麻醉）；落点 CaseRecordHomepage#assertBusinessFillForSave、MrmsCaseRecordHomepageAppService#assertHomepageBusinessFillForSave、前端 homepage-validate.ts；切口愈合 UI 合并为单列组合码 -->
<!-- MODE-B 2026-10-24b：FILL-002 仅有出院诊断行才校入院病情+转归；入院诊断病情不校；FILL-003 待出院/已出院必须有出院主诊，与 FILL-002 分离 -->
<!-- MODE-B 2026-10-31：BR-MRMS-HP-FILL-005 入院/出院已填行确诊时间必填；病理/损伤不校；落点 CaseRecordHomepage#validateAdmissionDischargeConfirmTimes、homepage-validate.ts；国基编码员默认按参与者 id=352288976819720192 / bus_no=PR00000053 解析姓名（H22010202493HomepageCodr*），禁止写死中文名 -->
<!-- MODE-B 2026-10-31c：BR-MRMS-HP-QLT-001 质控日期不得早于出院日（纠正先前「不得晚于」）；落点 CaseRecordHomepage#assertQltctrlDateNotBeforeDischarge、MrmsCaseRecordHomepageAppService#assertQltctrlDateNotBeforeDischargeForSave、homepage-validate#collectHomepageQltctrlDateErrors -->
<!-- MODE-B 2026-10-31d：BR-MRMS-HP-INP-001 住院信息章/顶栏 all 保存必填（Wave1+4101A 首页同源：adm_way/ntly/prfs/护理四天/联系人条件）；落点 CaseRecordHomepage#assertInpatientFillForSave、MrmsCaseRecordHomepageAppService#assertInpatientFillForSave、homepage-validate#collectHomepageInpatientFillErrors；勿拖到一键上传 -->
<!-- MODE-B 2026-11-03：BR-MRMS-HP-INP-001 补婚姻 mrg_stas（登记可空、首页保存必填）；AppService 探针须拷贝 request.mrgStasCode；CaseRecordAutoFillSupport#sumNursingCareDays 四档默认 0（无医嘱/无该级别亦 0，拒 null）；前端 homepage-form 空值 ?? 0 -->
<!-- MODE-B 2026-11-20：BR-MRMS-HP-INP-001 — 出院时间/离院方式仅出院医嘱已校对（VERIFIED/COMPLETED）或办理出院后轨才强制；开立 ACTIVE 未校对不拦保存；提交归档仍全量必填；落点 ServiceRequestQueryService#hasVerifiedDischargeAdvice、CaseRecordHomepage#assertInpatientFillForSave(requireDischargeProcessFields)、homepage-validate#collectHomepageInpatientFillErrors -->
<!-- MODE-B 2026-10-31e：病理 diag_code 非必填（自由文本可无码；有码无名称仍拦）；落点 CaseRecordHomepage#validatePathologyAndInjuryPairs、homepage-validate.ts -->
<!-- MODE-B 2026-10-31b：BR-MRMS-HP-PRINT-001 — 病案首页打印/预览/导出 PDF 前强制整页 saveHomepage(all)；保存失败不出纸；已归档脏数据须重提归档；落点前端 homepage/index.vue#ensureHomepageSavedBeforePrint，见 AS 06 §9.1 -->
<!-- MODE-B 2026-10-24c：loadPage 进页 basic 曾 force 同步登记主档；2026-10-26 改为 soft（尊重 manual），款员补录仍 force，医生保存回写主档 -->
<!-- MODE-B 2026-10-26b：人口学双向同步 — loadPage basic force=false；saveHomepage→HomepagePatientDemographicsSyncSupport 回写 adm_patient/address_extend；登记 IF-IP-REG-10 仍 force 刷首页；PatientDomainService 改档 identifierItems=null 不误删证件 -->
<!-- MODE-B 2026-11-04：BR-MRMS-HP-DEMO-002 — 非空保全+脏字段清空；首次住院登记不建空壳；建档=款台补录/打开或保存住院信息章；saveHomepage 仅 all/inpatient 回写人口学；force 空不挤已填；对齐 AS-IP-FIN-001 v1.32 -->
<!-- MODE-B 2026-11-03：CaseRecordDomainService#listByEncounterIds — 登记队列批量查档回填 profileEditEnabled（归档禁补录）；address_extend 增 currAddrPoscode；对齐 AS-IP-FIN-001 v1.31 -->
<!-- MODE-B 2026-10-26c：CaseRecordQueryService#listDraftByEncounterIds — 住院自动提交归档候选读侧；配合 outpatient/inpatientCaseAutoSubmitArchiveSwitch + Job -->
<!-- MODE-B 2026-10-31d：病案首页手术行护士列改为巡回护士下拉（ROLE_CIRCULATING_NURSE）；InitSurgeryAnesth#circulatingNurseOptions + CirculatingNurseOptionSupport；前端 load-homepage-procedure-options 不再调护士站皮试 ROLE_NURSE -->

