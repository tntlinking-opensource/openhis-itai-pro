# 医技工作量统计 · 应用服务详细设计（SDD）

> **详细设计编号**：AS-RPT-019-SDD · **版本**：v1.8 · **日期**：2026-11-24
> **应用服务编号**：AS-RPT-019（`docs/应用/zxplat-application/AppService/AS-RPT-019-医技工作量统计.md` v1.8）

---

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| **模块** | `zxplat-application/report/medicaltechworkload` |
| **边界** | 编排 **IF-RPT-MTW-01～07**；**只读**；消费 **Procedure 净执行（ONLY_TECH）** + **DeviceDispense**；**禁止**写库、禁止 App 直查 Repository |
| **编排权威** | AS-RPT-019 §1～§8 |
| **方法权威** | `DM-CLN-004` §6.2.10～6.2.11；`DM-WKF-007` §6.2.20～6.2.22；`DM-WKF-004`（`org_id` TECH 轴）；Criteria `NurseWorkloadProcedureReportCriteriaSupport` |
| **严格对齐** | IF-RPT-MTW-01～07 与 AS 母表一致 |
| **实现阶段口径** | **应用层已落地**（`MedicalTechWorkloadReportAppService`）；领域读侧复用护士工作量 Query API，Query 预置 **ONLY_TECH** |

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| **encounterScope** | `OUTPATIENT` / `INPATIENT` → AMB / IMP；必选；默认门诊 |
| **工作科室** | 可选 `organizationIds`（多选，遗留单选兼容）：仅 **TECH**；诊疗按 **`ServiceRequest.org_id IN`**（`serviceRequestOrganizationIds`）；耗材发放房挂靠 IN；人员下拉岗池 **`ROLE_MEDICAL_TECH`** 并集 |
| **SR 组织切片** | 固定 **`serviceRequestOrgClassMode = ONLY_TECH`**（**BR-RPT-MTW-027**）；已选科再 `org_id ∈` |
| **scope 预解析** | IF-02～07 调领域 QS 前必须：`setServiceRequestOrgClassMode(ONLY_TECH)` → `NurseWorkloadLoader#prepareNurseWorkloadQueryScopes` |
| **主 Tab** | `EXECUTION` / `CONSUMABLE`；导出仅当前主 Tab |
| **分页** | 明细默认 20；汇总无分页 |

### 1.3 与 AS / DM 的实现裁决（强制）

| 裁决 ID | 内容 |
| --- | --- |
| **MTW-SDD-R-001** | 人员下拉岗池 **仅** `ROLE_MEDICAL_TECH`；科室 **TECH**；诊疗次数按 SR 执行科室，**禁止**执行人岗池滤次数 |
| **MTW-SDD-R-002** | `prepareMedicalTechWorkloadQueryScopesSafely` **必须先** `ONLY_TECH` 再调 Loader（Loader 默认 EXCLUDE_TECH） |
| **MTW-SDD-R-003** | 诊疗事实走同一套 `buildNetCompletedSpecification`；靠 Query 模式切开护士/医技 |
| **MTW-SDD-R-004** | 导出空明细 → `RPT_MTW_201`；上限复用 `NurseWorkloadExportConstants`；文件名前缀 `MedicalTechWorkloadConstants.EXPORT_FILE_NAME_PREFIX` |
| **MTW-SDD-R-005** | IF-07 站卡：事实科轴 `assembleStationCardsFromFactRows`（SR.org / 发放房）；总览 **不**套医技岗执行人 IN |
| **MTW-SDD-R-006** | Request 可继承护士 Request 类型；Response/DTO/Mapper/Assembler/Enricher **允许复用** nurseworkload 包，契约以本 SDD IF 为准 |

---

## 2. 代码结构

```text
com/zxplat/application/report/medicaltechworkload/
  service/
    MedicalTechWorkloadReportAppService.java
  request/
    LoadMedicalTechWorkloadFormInitRequest.java
    MedicalTechWorkloadQueryRequest.java
    PageMedicalTechExecutionWorkloadDetailRequest.java
    PageMedicalTechConsumableWorkloadDetailRequest.java
    ListMedicalTechWorkloadStaffCardsRequest.java
    ExportMedicalTechWorkloadDetailRequest.java
```

> 复用（不在本包复制）：`NurseWorkloadLoader` / `NurseWorkloadAssembler` / `NurseWorkloadAmountEnricher` / `NurseWorkloadReportMapper` / 护士 Response·DTO；领域 `NurseWorkloadPageQuery`。

### 2.1 依赖注入表

| 依赖 | 用途 |
| --- | --- |
| `CurrentOperatorResolver` | Gate：登录上下文 |
| `TenantUtils` | Gate：租户 |
| `NurseWorkloadLoader` | scope / 类目 / hvcm（调用前已写 ONLY_TECH） |
| `ProcedureQueryService` | 诊疗汇总/明细（护士命名 API） |
| `DeviceDispenseQueryService` | 耗材汇总/明细 |
| `ServiceRequestQueryService` / `ActivityDefinitionQueryService` | 诊疗 enrich |
| `DeviceRequestQueryService` / `DeviceDefinitionQueryService` | 耗材 enrich |
| `PractitionerQueryService` / `PatientQueryService` / `EncounterQueryService` | 展示 enrich |
| `OrganizationQueryService` | `listOrganizationsForMedicalTech` |
| `PractitionerRoleScopeLoader` | `ROLE_MEDICAL_TECH` / `mapMedicalTechPractitionerIdsByWorkDepartment` |
| `TerminologyOptionLoader` | 类目/单位展示 |
| `NurseWorkloadAssembler` / `NurseWorkloadAmountEnricher` | 汇总装配与金额 |
| `ChargeDiscountApplySupport` | IF-01 `discountFeatureEnabled` |
| `NurseWorkloadReportMapper` | Request→Query / Excel |

### 2.2 领域方法白名单

| 类型 | 方法 | 用于 IF |
| --- | --- | --- |
| `NurseWorkloadLoader` | `prepareNurseWorkloadQueryScopes(query, needCategory, needHvcm)` | 02～07 |
| `ProcedureQueryService` | `summarizeNurseExecutionWorkloadByCategory` | 02 |
| `ProcedureQueryService` | `pageNurseExecutionWorkloadDetail` / `listNurseExecutionWorkloadDetail` | 03、06、07 |
| `DeviceDispenseQueryService` | `summarizeNurseConsumableWorkloadByHvcm` | 04 |
| `DeviceDispenseQueryService` | `pageNurseConsumableWorkloadDetail` / `listNurseConsumableWorkloadDetail` | 05、06、07 |
| `OrganizationQueryService` | `listOrganizationsForMedicalTech` | 01、07 |
| `PractitionerRoleScopeLoader` | `resolvePractitionerIdsForActiveRoleFilter(ROLE_MEDICAL_TECH, …)` / `mapMedicalTechPractitionerIdsByWorkDepartment` | 01、07 |
| `NurseWorkloadAssembler` / `NurseWorkloadAmountEnricher` | 同护士报表 | 02～07 |
| `NurseWorkloadReportMapper` | `toNurseWorkloadPageQuery` / Excel builders | 02～06 |

### 2.3 枚举、字典与值集

| 类别 | 代码实现锚点 | DM / AS 追溯 | 说明 |
| --- | --- | --- | --- |
| 就诊范围 | `MedicalTechWorkloadConstants.ENCOUNTER_SCOPE_*` | DM-ADM-002；BR-RPT-MTW-001/002 | OUTPATIENT/INPATIENT |
| SR 模式 | `MedicalTechWorkloadConstants.SR_ORG_CLASS_MODE_ONLY_TECH` | BR-RPT-MTW-027；`NurseWorkloadPageQuery.serviceRequestOrgClassMode` | ONLY_TECH |
| 组织分类 | `OrganizationClassification.TECH` | DM-ADM-004 | 工作科室 |
| 平台角色 | `PlatformRoleCodeConstants.ROLE_MEDICAL_TECH` | DM-ADM-005 | 岗池 |
| 诊疗来源表 | `TableNameConstants.WKF_SERVICE_REQUEST` | DM-CLN-004；BR-RPT-MTW-003 | 锚点 |
| 执行状态 | `EventStatus` | DM-CLN-004 | COMPLETED / CANCEL |
| 耗材状态 | `DispenseStatus` | DM-WKF-007 | 随扣库开关 |
| 主 Tab | `MedicalTechWorkloadConstants.MAIN_TAB_*` | BR-RPT-MTW-019 | EXECUTION/CONSUMABLE |
| 错误码 | `ErrorCodeConstants.RPT_MTW_*` | AS-RPT-019 §5 | 101/102/104/105/201 |
| 导出前缀 | `MedicalTechWorkloadConstants.EXPORT_FILE_NAME_PREFIX` | AS §1.3 | 「医技工作量」 |

### 2.4 白名单双向一致性复核

§2.2 方法均在 §3 编排序列出现；本场景 **无 Cmd 写库**；禁止白名单外 Repository。

---

## 3. 按接口 ID 命名展开

### 3.1 应用服务接口（方法白名单）

| IF | 应用服务方法 | 中文 | HTTP |
| --- | --- | --- | --- |
| IF-RPT-MTW-01 | `loadMedicalTechWorkloadFormInit` | 页面初始化 | `POST /api/app/medicalTechWorkloadReport/loadMedicalTechWorkloadFormInit` |
| IF-RPT-MTW-02 | `summarizeMedicalTechExecutionWorkload` | 诊疗执行汇总 | `POST /api/app/medicalTechWorkloadReport/summarizeMedicalTechExecutionWorkload` |
| IF-RPT-MTW-03 | `pageMedicalTechExecutionWorkloadDetail` | 诊疗执行明细分页 | `POST /api/app/medicalTechWorkloadReport/pageMedicalTechExecutionWorkloadDetail` |
| IF-RPT-MTW-04 | `summarizeMedicalTechConsumableWorkload` | 耗材使用汇总 | `POST /api/app/medicalTechWorkloadReport/summarizeMedicalTechConsumableWorkload` |
| IF-RPT-MTW-05 | `pageMedicalTechConsumableWorkloadDetail` | 耗材使用明细分页 | `POST /api/app/medicalTechWorkloadReport/pageMedicalTechConsumableWorkloadDetail` |
| IF-RPT-MTW-06 | `exportMedicalTechWorkloadDetail` | 导出明细 | `POST /api/app/medicalTechWorkloadReport/exportMedicalTechWorkloadDetail` |
| IF-RPT-MTW-07 | `listMedicalTechWorkloadStaffCards` | 人员卡片墙（含站卡） | `POST /api/app/medicalTechWorkloadReport/listMedicalTechWorkloadStaffCards` |

#### 3.1.1 编排约定

| 阶段 | 含义 | 失败时 |
| --- | --- | --- |
| **Gate** | 登录 / 租户 / encounterScope / 日期窗 / 导出主 Tab | `BusinessException`（RPT_MTW_*），不进入 Pre |
| **Pre** | 岗池收窄 → **ONLY_TECH** → Loader → 领域 QS → enrich | 业务异常或空结果 |
| **Cmd** | — | 无写库 |
| **Asm** | Assembler / Mapper → Response / Excel | — |

---

### 3.2 IF-RPT-MTW-01 `loadMedicalTechWorkloadFormInit`

#### Request（`LoadMedicalTechWorkloadFormInitRequest`，可继承护士 Init）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `encounterScope` | String | 否 | 空则默认门诊；科室下拉不随域变化 |
| `organizationIds` / `organizationId` | `List<Long>` / Long | 否 | TECH 工作科室多选；已选时人员下拉并集收窄；单选遗留兼容 |

#### Response（复用 `LoadNurseWorkloadFormInitResponse`）

| 字段 | 说明 |
| --- | --- |
| `defaultEncounterScope` / `defaultDateFrom` / `defaultDateTo` | 默认门诊+当日 |
| `encounterScopeOptions` | 门诊/住院 |
| `organizationOptions` | **仅 TECH** |
| `nurseOptions` | 医技人员下拉（字段名历史复用） |
| `discountFeatureEnabled` | 折扣开关 |

#### 领域编排序列

| 序号 | 类型 | 调用 |
| --- | --- | --- |
| 1 | Gate | `CurrentOperatorResolver#requireOperatorId` |
| 2 | Gate | `TenantUtils#getCurrentTenantId` |
| 3 | Pre | `listMedicalTechPractitionersByWorkDepartment`（ROLE_MEDICAL_TECH） |
| 4 | Pre | `OrganizationQueryService#listOrganizationsForMedicalTech` |
| 5 | Asm | 装配 Init Response |

---

### 3.3 IF-RPT-MTW-02 `summarizeMedicalTechExecutionWorkload`

#### Request（`MedicalTechWorkloadQueryRequest`）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `encounterScope` | String | 是 | OUTPATIENT/INPATIENT |
| `dateFrom` / `dateTo` | LocalDate | 是 | 闭区间 |
| `organizationIds` / `organizationId` | `List<Long>` / Long | 否 | TECH 工作科室多选；空=总览；单选遗留兼容 |
| `practitionerId` | Long | 否 | 单人优先 |

#### Response（复用 `SummarizeNurseExecutionWorkloadResponse`）

| 字段 | 说明 |
| --- | --- |
| `rows[]` | category 汇总行 |
| `totalExecutionCount` / `totalSaleAmount` 等 | 页脚 |

#### 领域编排序列

| 序号 | 类型 | 调用 |
| --- | --- | --- |
| 1 | Gate | `validateMedicalTechWorkloadQueryRequest` |
| 2 | Pre | `NurseWorkloadReportMapper#toNurseWorkloadPageQuery` |
| 3 | Pre | `applyWorkDepartmentScope`（医技岗） |
| 4 | Pre | `prepareMedicalTechWorkloadQueryScopesSafely(query, true, false)` |
| 5 | Pre | `ProcedureQueryService#summarizeNurseExecutionWorkloadByCategory` |
| 6 | Pre | `TerminologyOptionLoader#buildLabelMap(ACTIVITY_CATEGORY_CODE)` |
| 7 | Asm | `NurseWorkloadAssembler#buildExecutionSummaryResponse` + 金额合计 |

---

### 3.4 IF-RPT-MTW-03 `pageMedicalTechExecutionWorkloadDetail`

#### Request（分页字段 + 同 IF-02 筛选）

| 字段 | 说明 |
| --- | --- |
| `pageNo` / `pageSize` | 默认 20；上限同护士 |

#### Response（复用 `PageNurseExecutionWorkloadDetailResponse`）

#### 领域编排序列

| 序号 | 类型 | 调用 |
| --- | --- | --- |
| 1～4 | Gate/Pre | 同 IF-02（含 ONLY_TECH） |
| 5 | Pre | `ProcedureQueryService#pageNurseExecutionWorkloadDetail` |
| 6 | Pre | 批量 SR / Activity / Practitioner / Patient / Encounter enrich |
| 7 | Asm | `enrichExecutionDetailRows` + `enrichExecutionDetailAmounts` |

---

### 3.5 IF-RPT-MTW-04 / 05 耗材汇总与明细

编排序列同护士耗材 IF，差异：岗池医技；prepare 时 `needExecutionCategory=false, needConsumableHvcm=true`；仍先写 ONLY_TECH（诊疗无关但统一入口）。

| IF | 领域读 |
| --- | --- |
| 04 | `DeviceDispenseQueryService#summarizeNurseConsumableWorkloadByHvcm` |
| 05 | `DeviceDispenseQueryService#pageNurseConsumableWorkloadDetail` + 耗材 enrich/金额 |

---

### 3.6 IF-RPT-MTW-06 `exportMedicalTechWorkloadDetail`

| 序号 | 类型 | 调用 |
| --- | --- | --- |
| 1 | Gate | 筛选项 + `mainTabCode` |
| 2 | Pre | ONLY_TECH + 循环分页明细（步长/上限同护士导出常量） |
| 3 | Asm | Mapper Excel；文件名 `医技工作量_{主Tab}_{timestamp}.xlsx` |
| — | Gate | 0 行 → `RPT_MTW_201` |

---

### 3.7 IF-RPT-MTW-07 `listMedicalTechWorkloadStaffCards`

| 序号 | 类型 | 调用 |
| --- | --- | --- |
| 1 | Gate | 同汇总筛选项 |
| 2 | Pre | 已选科：`serviceRequestOrganizationIds=[orgId]`（执行科室）；未选科：不按执行人收窄 |
| 3 | Pre | ONLY_TECH prepare（总览可跳过类目/hvcm 预装） |
| 4 | Pre | `listNurseExecutionWorkloadDetail`（ONLY_TECH±执行科）+ `listNurseConsumableWorkloadDetail`（**发放房 TECH 轴**；**禁止**药品轨） |
| 5 | Asm | 金额 enrich（ChargeItem：`SETTLED∪PENDING`；优先 `procedure_id`，未挂经 reqId 全局认领一次）→ 按人分桶；未选科室按事实科轴装配 `stationCards` 且 `cards=[]`；`totalMedicationSaleAmount=0` |

---

## 4. QueryService 与领域事件

| 读侧 | 说明 |
| --- | --- |
| Procedure / DeviceDispense QS | 复用护士工作量方法名；过滤靠 `NurseWorkloadPageQuery.serviceRequestOrgClassMode` |
| Criteria | `NurseWorkloadProcedureReportCriteriaSupport#buildServiceRequestOrgClassPredicate`（ONLY_TECH → EXISTS TECH org）；耗材 `NurseWorkloadDeviceDispenseReportCriteriaSupport` 发放房 TECH 轴；**医技禁止药品轨 Criteria** |

本应用服务 **不订阅、不发布**领域事件；页面手动查询刷新。

---

## 5. 写库顺序（核心写接口视角）

本场景 **无写接口**；无 Cmd、无事务写边界。

---

## 6. 非功能性需求实现（收敛为承诺表）

| 承诺 | 实现落点 |
| --- | --- |
| 禁月窗巨型 encounter IN | Loader 写 `resolvedEncounterClassCode`；Criteria Encounter.class EXISTS |
| ONLY_TECH 先于 Loader | `prepareMedicalTechWorkloadQueryScopesSafely` |
| 金额分块 IN | `NurseWorkloadAmountEnricher` + `ID_IN_QUERY_CHUNK_SIZE` |
| 站卡禁 N+1 查岗 | 站卡分桶 `assembleStationCardsFromFactRows`（SR.org / 发放房挂靠科）；总览不按岗循环查人 |
| 站卡禁多岗重加 | **BR-RPT-MTW-024**：禁止人员卡按多岗整段计入多站 |
| 导出上限 | `NurseWorkloadExportConstants.EXPORT_MAX_ROWS` |

---

## 7. 测试要点

| 项 | 断言 |
| --- | --- |
| ONLY_TECH | TECH-SR 进医技汇总；护士 EXCLUDE_TECH 同窗不见 |
| 岗池 | 仅 ROLE_MEDICAL_TECH；护士账号不入下拉 |
| 科室 | 下拉/站卡仅 TECH |
| 代执行 | 护士执行 TECH-SR → 医技有数、护士无数 |
| 导出 | 前缀「医技工作量」；空明细 RPT_MTW_201 |
| 性能 | 月窗住院不预装全 IMP id |

---

## 8. 变更历史

| 版本 | 日期 | 说明 |
| --- | --- | --- |
| v1.8 | 2026-11-24 | 对齐 **AS-RPT-019 v1.8**：执行科室轴；金额已结∪待结；reqId 全局认领；废止总览执行人岗池滤次数 |
| v1.5 | 2026-11-24 | 对齐 **AS-RPT-019 v1.5**：金额曾写仅 `procedure_id`（**v1.8 补 reqId 认领**） |
| v1.4 | 2026-11-24 | 对齐 **AS-RPT-019 v1.4**：耗材按发放房挂靠科，禁止岗池过滤 |
| v1.3 | 2026-11-24 | 对齐 **AS-RPT-019 v1.3**：站卡事实科轴；废止医技药品轨；金额曾写优先 procedure_id |
| v1.2 | 2026-11-24 | 对齐 **AS-RPT-019 v1.2**：**BR-RPT-MTW-028/029**（药品块已由 v1.3 废止）+ 耗材发放房仅 TECH |
| v1.1 | 2026-11-24 | **独立成稿**：按 SDD 八章骨架重写；补全 IF 字段/编排序列与依赖白名单 |
| v1.0 | 2026-11-24 | 首版薄壳（差异表）；对齐已落地 AppService |
