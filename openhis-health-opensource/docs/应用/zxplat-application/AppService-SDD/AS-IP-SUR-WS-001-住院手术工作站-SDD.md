# 住院手术工作站 · 应用服务详细设计（SDD）

> **应用服务编号**：AS-IP-SUR-WS-001  
> **版本**：v1.6 · **日期**：2026-10-31

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| 模块 | 住院 **手术工作站**（巡回护士） |
| 实现阶段口径 | **混合**：IF-IP-SUR-WS-**00～03** 已落地；IF-**04～07** 为**目标态全量契约**（委派护士站 Billing/Cost/Audit/Execute，待 App 方法挂接） |
| 编排权威 | `AS-IP-SUR-WS-001-住院手术工作站.md` v2.8 |
| 方法权威 | `DM-WKF-004`、`DM-CLN-004`、`DM-ADM-011`；护士站 AS-SDD **AS-IP-NUR-003/004/005/006/012**；打印运行时 **AS-BAS-PRT-001** |
| 严格对齐 | IF **IF-IP-SUR-WS-00～09**（08 为前端打印编排；**09** 取消执行+退回草稿） |

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| HTTP | 一律 **`POST /api/app/inpatientSurgeryWorkstation/{methodName}`** |
| 校执旁路 | `VerifyNurseStationOrdersRequest.surgeryWorkstationVerify` / `ExecuteNurseStationOrdersRequest.surgeryWorkstationExecute` = `true` |
| 枚举 | 持久化 String **code** |

## 2. 代码结构

```text
com.zxplat.application.inpatient.surgeryworkstation/
  service/InpatientSurgeryWorkstationAppService.java
  constants/InpatientSurgeryWorkstationConstants.java
  request/PageSurgeryWorkstationPatientQueueRequest.java
  response/PageSurgeryWorkstationPatientQueueResponse.java
com.zxplat.application.shared.surgeryanesthworkstation/
  SurgeryAnesthWorkstationOrgScopeSupport.java
  SurgeryAnesthWorkstationPatientQueueSupport.java
  SurgeryAnesthWorkstationPatientQueueAssembler.java
  dto/SurgeryAnesthWorkstationPatientQueueItemDto.java
com.zxplat.application.inpatient.nursestation.orderaudit/
  service/NurseStationOrderAuditAppService.java
  request/VerifyNurseStationOrdersRequest.java
com.zxplat.application.inpatient.nursestation.orderexecute/
  service/NurseStationOrderExecuteAppService.java
  request/ExecuteNurseStationOrdersRequest.java
```

目标态扩展（待生成）：

```text
  request/PageSurgeryWorkstationOrdersRequest.java
  response/PageSurgeryWorkstationOrdersResponse.java
  request/ConfirmSurgeryWorkstationSupplementPricingRequest.java
  request/QuerySurgeryWorkstationCostDetailRequest.java
  service/InpatientSurgeryWorkstationBillingDelegate.java   # 薄委派 NurseStationInpatientBillingAppService
  service/InpatientSurgeryWorkstationCostDelegate.java      # 薄委派 NurseStationCostDetailAppService
```

### 2.1 依赖注入表（`InpatientSurgeryWorkstationAppService`）

| 依赖 | 用途 |
| --- | --- |
| `CurrentPractitionerResolver` | Gate 医务人员 |
| `SurgeryAnesthWorkstationOrgScopeSupport` | IF-00 科室 Option |
| `SurgeryAnesthWorkstationPatientQueueSupport` | IF-01 队列 |
| `SurgeryAnesthWorkstationPatientQueueAssembler` | IF-01 卡片 |
| `NurseStationOrderAuditAppService` | IF-02 校对委派；IF-09 退回草稿委派 |
| `NurseStationOrderExecuteAppService` | IF-03 执行委派 |
| `NurseStationOrderCancelExecuteAppService` | IF-09 取消执行对冲委派 |
| `ProcedureQueryService` | IF-09 由 procedureId 反查 requestId |

### 2.2 领域方法白名单

| 类型#方法 | 用于 IF |
| --- | --- |
| `NurseStationOrderAuditAppService#verifyNurseStationOrders` | 02 |
| `NurseStationOrderExecuteAppService#executeNurseStationOrders` | 03 |
| `NurseStationOrderCancelExecuteAppService#cancelNurseStationOrderExecutions` | 09 |
| `NurseStationOrderAuditAppService#rejectNurseStationOrders` | 09 |
| `NurseStationInpatientBillingAppService#listSupplementParentOrders` | 05（目标） |
| `NurseStationInpatientBillingAppService#confirmSupplementNurseStationPricing` | 06（目标） |
| `NurseStationCostDetailAppService#queryInpatientCostDetail` | 07（目标） |
| `ServiceRequestDomainService#verifyInpatientNurseOrder` 等 | 经护士站 App 间接 |

### 2.3 枚举、字典与值集（DM 与代码可追溯）

| 类别 | 代码实现锚点 | DM 追溯锚点 | 说明 |
| --- | --- | --- | --- |
| 请求状态 | `com.zxplat.domain.share.enums.RequestStatus` | `DM-WKF-004` §5 状态机 | IF-02/03 Pre |
| 费用来源 | `com.zxplat.domain.share.enums.GenerateSource` | `DM-ADM-011` §3 `generate_source_enum` | 执行/划价分码 |
| 队列过滤 | `SurgeryAnesthWorkstationPatientQueueSupport.SurgeryPresenceFilter` | `住院手术-已定业务口径` v0.28 §11 | SIGNED_SURGERY / NONE |
| 手术类目 | `ServiceRequest.categoryEnum` 字段 | `DM-WKF-004` §3 类目 **24** | 手术本体 |

## 3. 按接口 ID 命名展开

### 3.1 应用服务接口（方法白名单）

| IF | 应用服务方法（英文） | 中文方法名 | HTTP |
| --- | --- | --- | --- |
| IF-IP-SUR-WS-00 | `listSurgeryAnesthOrganizations` | 列出手麻科室 | POST /api/app/inpatientSurgeryWorkstation/listSurgeryAnesthOrganizations |
| IF-IP-SUR-WS-01 | `pagePatientQueue` | 分页患者队列 | POST /api/app/inpatientSurgeryWorkstation/pagePatientQueue |
| IF-IP-SUR-WS-02 | `verifySurgeryOrders` | 校对手术本体 | POST /api/app/inpatientSurgeryWorkstation/verifySurgeryOrders |
| IF-IP-SUR-WS-03 | `executeSurgeryOrders` | 执行手术本体 | POST /api/app/inpatientSurgeryWorkstation/executeSurgeryOrders |
| IF-IP-SUR-WS-09 | `cancelExecuteSurgeryOrders` | 取消执行+退回草稿 | POST /api/app/inpatientSurgeryWorkstation/cancelExecuteSurgeryOrders |
| IF-IP-SUR-WS-04 | `pageSurgeryWorkstationOrders` | 查询手术本体医嘱 | POST /api/app/inpatientSurgeryWorkstation/pageSurgeryWorkstationOrders |
| IF-IP-SUR-WS-05 | `listSurgerySupplementParentOrders` | 查询手术划价父项 | POST /api/app/inpatientSurgeryWorkstation/listSurgerySupplementParentOrders |
| IF-IP-SUR-WS-06 | `confirmSurgerySupplementPricing` | 确认手术划价 | POST /api/app/inpatientSurgeryWorkstation/confirmSurgerySupplementPricing |
| IF-IP-SUR-WS-07 | `querySurgeryCostDetail` | 查询手术费用统计 | POST /api/app/inpatientSurgeryWorkstation/querySurgeryCostDetail |
| IF-IP-SUR-WS-08 | （前端）`printSurgeryTempOrder` | 预览并打印该手术医嘱单 | 无独立后端写接口；读医生站/校对列表 + `print(preview)` |

#### 3.1.1 编排约定

| 阶段 | 含义 | 失败时 |
| --- | --- | --- |
| Gate | 医务人员/参数 | 中止 |
| Pre | Query 快照 | 抛异常，不进 Cmd |
| Cmd | 委派护士站写核 | 事务回滚 |
| Asm | DTO 装配 | — |

### 3.2 IF-IP-SUR-WS-00 `listSurgeryAnesthOrganizations`（列出手麻科室）

**Request**：空或 `{}`

**Response**：`List<OptionDto>`（`value`=organizationId，`label`=科室名）

**领域编排序列**

| 序号 | 阶段 | 调用 | 说明 |
| --- | --- | --- | --- |
| 1 | Gate | `CurrentPractitionerResolver#requirePractitionerId` | 未绑定 → EX_IP_SUR_WS_101 |
| 2 | Asm | `SurgeryAnesthWorkstationOrgScopeSupport#listSurgeryAnesthOrganizationOptions` | 未配科室 → 空列表 |

### 3.3 IF-IP-SUR-WS-01 `pagePatientQueue`（分页患者队列）

**Request 字段**

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| organizationIds | List\<Long\> | 否 | 勾选手麻科室 |
| includeAllPatients | Boolean | 否 | true=不按手术门槛 |
| stayScope | String | 否 | `SurgeryAnesthWorkstationStayScope`：空/`IN_HOSPITAL`=在科四态（不含 `REGISTERED`）；`NOT_IN_HOSPITAL`=仅 `DISCHARGED`；`ALL`=在科∪离院 |
| page / size | int | 是 | 分页 |

**状态口径（BR-IP-SUR-WS-008）**

| stayScope | statusEnumIn |
| --- | --- |
| 空 / `IN_HOSPITAL`（默认） | `IN_PROGRESS`/`ON_HOLD`/`PENDING`/`COMPLETED`（对齐护士站「在科」；**不**含待入科） |
| `NOT_IN_HOSPITAL` | `DISCHARGED`（已离院查阅；**不**要求预交金流水 EXISTS） |
| `ALL` | 上表在科 ∪ `DISCHARGED` |

读侧：`pageQuery.statusEnumIn` → `EncounterContextReader#pageInpatientEncounterContexts`；通用 Criteria **须消费** `statusEnumIn`（不得落入登记列表路径被忽略）。

**Response**：`PageSurgeryWorkstationPatientQueueResponse`（`SurgeryAnesthWorkstationPatientQueueItemDto` 行）

**卡片行字段（Asm 出参，对齐护士站主信息；不含待校/待执）**

| 字段 | 说明 |
| --- | --- |
| encounterId / accountId / encounterBusNo / status* | 就诊锚点与状态 |
| patient* / gender* / ageText | 身份 |
| organization* / wardId·wardName / houseName / bedId·bedName | 科室·病区·病房·床 |
| contractDisplay / insutype | 费用性质·险种 |
| diagnosisSummary | 诊断摘要（`includeDiagnosisSnapshot=true` → diagnosisJson 拼装，含 `[主]`） |
| attendingDoctorName / primaryNurseName | 医护 |
| availableBalance / accountBalance* / pendingSettlementTotal / accountBalanceDisplayMode / lowBalanceWarning | 余额展示（与护士站 IF-IP-NUR-02 同口径：现金户 − 待结算 + 反结待再结模式） |
| startTime / paidAmount | 入院时间 / 已支付 |

**编排序列**

| 序号 | 阶段 | 调用 | 说明 |
| --- | --- | --- | --- |
| 1 | Gate | `CurrentPractitionerResolver#requirePractitionerId` | |
| 2 | Pre | `SurgeryAnesthWorkstationPatientQueueSupport#normalizeRequestedOrganizationIds` | |
| 3 | Pre | `SurgeryAnesthWorkstationPatientQueueSupport#pagePatientQueue` | stayScope→statusEnumIn；filter= SIGNED_SURGERY 或 NONE；**加载诊断快照** |
| 4 | Asm | `SurgeryAnesthWorkstationPatientQueueAssembler#toPatientQueueItems` | 含费用性质/诊断/余额（待结算批量预取）/病房补全 |

### 3.4 IF-IP-SUR-WS-02 `verifySurgeryOrders`（校对手术本体）

**Request**：复用 `VerifyNurseStationOrdersRequest`（items、encounterId 等，与 **AS-IP-NUR-003-SDD** 一致）

**Response**：`VerifyNurseStationOrdersResponse`

**编排序列**

| 序号 | 阶段 | 调用 | 说明 |
| --- | --- | --- | --- |
| 1 | Gate | request 非空 | 空 → EX_IP_SUR_WS_103 |
| 2 | Cmd | 置 `request.surgeryWorkstationVerify=true` | |
| 3 | Cmd | `NurseStationOrderAuditAppService#verifyNurseStationOrders(VerifyNurseStationOrdersRequest)` | 写库点；复用 §3 护士站序列 |

**失败码**：护士站 EX-IP-AUD-* 同源；本站 EX_IP_SUR_WS_101/103

### 3.5 IF-IP-SUR-WS-03 `executeSurgeryOrders`（执行手术本体）

**Request**：`ExecuteNurseStationOrdersRequest`

**Response**：`ExecuteNurseStationOrdersResponse`

**编排序列**

| 序号 | 阶段 | 调用 | 说明 |
| --- | --- | --- | --- |
| 1 | Gate | request 非空 | EX_IP_SUR_WS_103 |
| 2 | Cmd | `request.surgeryWorkstationExecute=true` | |
| 3 | Cmd | `NurseStationOrderExecuteAppService#executeNurseStationOrders` | 写库点 |

### 3.5a IF-IP-SUR-WS-09 `cancelExecuteSurgeryOrders`（取消执行+退回草稿，**BR-IP-SUR-WS-011**）

**Request**：复用 `CancelNurseStationOrderExecutionsRequest`（`encounterIds`/`procedureIds`/`statusReasonText`；本站强制 `surgeryAnesthWorkstationScope=true`）

**Response**：`CancelNurseStationOrderExecutionsResponse`

**编排序列**

| 序号 | 阶段 | 调用 | 说明 |
| --- | --- | --- | --- |
| 1 | Gate | procedureIds 非空 | EX_IP_SUR_WS_103 |
| 2 | Pre | 取消原因缺省 `SURGERY_WS_CANCEL_EXECUTE_REASON`；置手麻旁路 | |
| 3 | Cmd | `NurseStationOrderCancelExecuteAppService#cancelNurseStationOrderExecutions` | CANCEL 对冲；同 **AS-IP-NUR-012** |
| 4 | Pre | `ProcedureQueryService#listByIds` → 收集 `wkf_service_request` requestId | |
| 5 | Pre | `ServiceRequestQueryService#mapListModelsByIds` + `matchesSurgeryApply`；仅 ACTIVE/VERIFIED（对齐 AUD 白名单） | |
| 6 | Cmd | `NurseStationOrderAuditAppService#rejectNurseStationOrders`（手麻旁路） | → DRAFT；同 **IF-IP-AUD-03** |
| 7 | Asm | 沿用取消出参；空 message 补「已取消执行并退回草稿」 | |

**事务**：外层 `@Transactional`；取消与退回同事务回滚。

### 3.6 IF-IP-SUR-WS-04 `pageSurgeryWorkstationOrders`（目标态）

**Request**：与 `ListNurseStationAuditOrdersRequest` / 执行列表 Request 同构 + `surgeryApplyOnly=true`

**编排序列**：Gate → 委派 `NurseStationOrderAuditAppService#list…` 或 Execute `#list…`（按 tab 参数）；Pre 强制 `InpatientNurseStationSurgeryApplyScopeSupport`

### 3.7 IF-IP-SUR-WS-05～07（目标态）

| IF | 委派 |
| --- | --- |
| 05 | `NurseStationInpatientBillingAppService#listSupplementParentOrders` + 过滤主术式 + BR-IP-PRC-036 |
| 06 | `NurseStationInpatientBillingAppService#confirmSupplementNurseStationPricing` + surgery-pricing |
| 07 | `NurseStationCostDetailAppService#query…` + `surgeryStatisticsOnly=true`；读核 `NurseStationCostDetailSurgeryStatisticsSupport`：**`surgery-execute`/`surgery-pricing` 进**；**`nurse-pricing`/`anesthesia-*` 不进**（**BR-IP-SUR-WS-007** / **BR-IP-CDT-022**） |

### 3.8 IF-IP-SUR-WS-08 手术医嘱单预览打印（前端，**BR-IP-SUR-WS-010**）

| 项 | 说明 |
| --- | --- |
| 入口 | 手术执行行内「打印」→ `handleSurgeryRowPrint` → `printSurgeryTempOrder` |
| 取数 | `orderPrintDataSource=surgery_workstation`（与执行页同 `listNurseStationOrderExecute`：`surgeryApplyOnly`+`surgeryWorkstationList` 四态合并） |
| 过滤 | 后端已限定手术域；前端仅 `tempOrderRowScope` 收窄到**当前行**手术申请；**禁止**再按 category 瞎滤 |
| 预览 | `preview=true` → 预览窗确认后送打 |
| 场景 | `PRINT_SCENARIO.ipTempOrderPrint`；`jobName=手术医嘱` |
| 院点 | 国基 override 须支持 `surgery_workstation` 取数 |
| 读 API | 同手术执行列表；不写手术工作站 AppService |

## 4. QueryService 与领域事件

校对/执行/划价写事件由护士站域服务发布；读侧 `InpatientOrderListSkeleton` 与 `InpatientNurseStationCostDetailLoader` 最终一致，与 **AS-IP-NUR-003-SDD** 相同。

## 5. 写库顺序（核心写接口视角）

| IF | App 方法 | Cmd 落库 | 事务 |
| --- | --- | --- | --- |
| 02 | verifySurgeryOrders | 同 IF-IP-AUD-02 序号 | 单事务整批 |
| 03 | executeSurgeryOrders | 同 IF-IP-EXE-02 | 单事务 |
| 09 | cancelExecuteSurgeryOrders | 先 CXL-01 再 AUD-03 | 单事务（取消+退回） |
| 06 | confirmSurgerySupplementPricing | 同 IF-IP-PRC-04 | 单事务 |

## 6. 非功能性需求实现

### 6.1 幂等性

校执写路径由护士站域 Gate 保证；无额外 Idempotency-Key。

### 6.2 并发控制

同护士站：同一 requestId 并发校执 → 域层乐观/状态 Gate。

### 6.3 审计

`CurrentPractitionerResolver` 解析校对人/执行人。

## 7. 测试要点

| 层级 | 场景 | 优先级 |
| --- | --- | --- |
| 功能 | IF-00 空科室 | P0 |
| 功能 | IF-01 默认仅有手术 | P0 |
| 功能 | IF-02/03 委派旁路 Flag | P0 |
| 功能 | IF-09 取消执行后 SR 须 DRAFT（非残留 VERIFIED） | P0 |
| 集成 | 护士站不能校执手术本体 | P0 |
| 功能 | IF-08 行内打印仅当前手术 + 先预览 | P0 |

## 8. 变更历史

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| v1.7 | 2026-11-11 | **代码先行回写**：手术划价 IF-IP-PRC-01 `surgery-pricing` 耗材取药模板键=登录手术室（**BR-IP-PRC-017**）；与护士/麻醉互不影响；对齐 **AS v2.10** |
| v1.6 | 2026-10-31 | **代码先行回写**：IF-09 / BR-IP-SUR-WS-011——`cancelExecuteSurgeryOrders`=取消对冲+退回草稿 |
| v1.5 | 2026-10-30 | **代码先行回写**：IF-08 / BR-IP-SUR-WS-010——手术行内预览打印；国基 override 对齐 applyScope+rowScope |
| v1.4 | 2026-10-29 | **代码先行回写**：IF-01 `stayScope` + 在科默认（排除待入科）；通用路径消费 `statusEnumIn`（BR-IP-SUR-WS-008） |
| v1.3 | 2026-10-29 | **代码先行回写**：IF-01 诊断快照开启；余额对齐护士站（待结算扣减 + 反结待再结） |
| v1.2 | 2026-10-29 | **代码先行回写**：IF-07 手术统计排除护士/麻醉分码，与麻醉统计互斥 |
| v1.1 | 2026-10-29 | **代码先行回写**：IF-01 卡片字段补齐（费用性质/险种/诊断/余额/病房/医护） |
| v1.0 | 2026-10-29 | 初稿；00～03 对齐代码；04～07 目标态委派 |
