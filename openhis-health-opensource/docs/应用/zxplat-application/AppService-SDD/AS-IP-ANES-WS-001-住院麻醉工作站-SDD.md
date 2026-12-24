# 住院麻醉工作站 · 应用服务详细设计（SDD）

> **应用服务编号**：AS-IP-ANES-WS-001  
> **版本**：v1.7 · **日期**：2026-11-11

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| 模块 | 住院 **麻醉工作站** |
| 实现阶段口径 | **混合**：IF-**00～01** 已落地；IF-**02～13** **目标态全量契约**（CRUD 委派 `InpatientDoctorStationSurgeryAnesthAppService`；校执/划价/统计委派护士站） |
| 编排权威 | `AS-IP-ANES-WS-001-住院麻醉工作站.md` v1.11 |
| 方法权威 | 手麻申请编排（医生站 surgeryanesth 包）；`DM-WKF-004`、`DM-MED-003`、`DM-ADM-011` |
| 严格对齐 | IF **IF-IP-ANES-WS-00～13** |

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| HTTP 前缀 | **`POST /api/app/inpatientAnesthesiaWorkstation/{methodName}`** |
| 麻醉识别 | 申请单号 **AA 前缀**（`InpatientNurseStationAnesthesiaApplyScopeSupport`） |

## 2. 代码结构

```text
com.zxplat.application.inpatient.anesthesiaworkstation/
  service/InpatientAnesthesiaWorkstationAppService.java
  constants/InpatientAnesthesiaWorkstationConstants.java
  request/PageAnesthesiaWorkstationPatientQueueRequest.java
  response/PageAnesthesiaWorkstationPatientQueueResponse.java
com.zxplat.application.inpatient.doctorstation.surgeryanesth/
  service/InpatientDoctorStationSurgeryAnesthAppService.java
  request/*Anesthesia*
  response/*Anesthesia*
  mapper/InpatientDoctorStationSurgeryAnesthMapper.java
  mapper/InpatientDoctorStationSurgeryAnesthMapperImpl.java
com.zxplat.application.shared.surgeryanesthworkstation/   # 与手术站共用
```

目标态：`InpatientAnesthesiaWorkstationAppService` 注入 `InpatientDoctorStationSurgeryAnesthAppService`、`NurseStationOrderAuditAppService`、`NurseStationOrderExecuteAppService`、`NurseStationInpatientBillingAppService`、`NurseStationCostDetailAppService`。

### 2.2 领域方法白名单（摘录）

| 调用 | IF |
| --- | --- |
| `InpatientDoctorStationSurgeryAnesthAppService#initSurgeryAnesth` | 02 |
| `#listAnesthesiaApplyForms` | 03 |
| `#getAnesthesiaApplyFormDetail` | 04 |
| `#saveAnesthesiaApplyForm` | 05 |
| `#signAnesthesiaApplyForm` | 06 |
| `#withdrawAnesthesiaApplyForm` | 07 |
| `#deleteAnesthesiaApplyForm` | 08 |
| `NurseStationOrderAuditAppService#verifyNurseStationOrders` | 09 |
| `NurseStationOrderExecuteAppService#executeNurseStationOrders` | 10 |
| `NurseStationInpatientBillingAppService#listSupplementParentOrders` | 11 |
| `#confirmSupplementNurseStationPricing` | 12 |
| `NurseStationCostDetailAppService#queryInpatientCostDetail` | 13 |

### 2.3 枚举、字典与值集

| 类别 | 代码实现锚点 | DM 追溯锚点 | 说明 |
| --- | --- | --- | --- |
| 剂量单位 | `SaveAnesthesiaApplyFormRequest.doseUnitCode` | `DM-MED-003` §3 术语 dose_unit | IF-05 |
| 麻醉方法 | `SaveAnesthesiaApplyFormRequest.anesthesiaMethodCode` | `DM-WKF-004` 手术横表字段 | 关联带回 |
| 费用来源 | `GenerateSource.ANESTHESIA_PRICING` / `ANESTHESIA_EXECUTE` | `DM-ADM-011` §3 | IF-10/12 |

## 3. 按接口 ID 命名展开

### 3.1 应用服务接口（方法白名单）

| IF | 应用服务方法 | 中文方法名 | HTTP |
| --- | --- | --- | --- |
| IF-IP-ANES-WS-00 | `listSurgeryAnesthOrganizations` | 列出手麻科室 | POST /api/app/inpatientAnesthesiaWorkstation/listSurgeryAnesthOrganizations |
| IF-IP-ANES-WS-01 | `pagePatientQueue` | 分页患者队列 | POST /api/app/inpatientAnesthesiaWorkstation/pagePatientQueue |
| IF-IP-ANES-WS-02 | `initAnesthesiaWorkstation` | 初始化麻醉页 | POST /api/app/inpatientAnesthesiaWorkstation/initAnesthesiaWorkstation |
| IF-IP-ANES-WS-03 | `listAnesthesiaApplyForms` | 麻醉申请列表 | POST /api/app/inpatientAnesthesiaWorkstation/listAnesthesiaApplyForms |
| IF-IP-ANES-WS-04 | `getAnesthesiaApplyFormDetail` | 麻醉申请详情 | POST /api/app/inpatientAnesthesiaWorkstation/getAnesthesiaApplyFormDetail |
| IF-IP-ANES-WS-05 | `saveAnesthesiaApplyForm` | 保存麻醉申请 | POST /api/app/inpatientAnesthesiaWorkstation/saveAnesthesiaApplyForm |
| IF-IP-ANES-WS-06 | `signAnesthesiaApplyForm` | 签发麻醉申请 | POST /api/app/inpatientAnesthesiaWorkstation/signAnesthesiaApplyForm |
| IF-IP-ANES-WS-07 | `withdrawAnesthesiaApplyForm` | 撤回麻醉申请 | POST /api/app/inpatientAnesthesiaWorkstation/withdrawAnesthesiaApplyForm |
| IF-IP-ANES-WS-08 | `deleteAnesthesiaApplyForm` | 删除麻醉草稿 | POST /api/app/inpatientAnesthesiaWorkstation/deleteAnesthesiaApplyForm |
| IF-IP-ANES-WS-09 | `verifyAnesthesiaOrders` | 校对麻醉医嘱 | POST /api/app/inpatientAnesthesiaWorkstation/verifyAnesthesiaOrders |
| IF-IP-ANES-WS-10 | `executeAnesthesiaOrders` | 执行麻醉医嘱 | POST /api/app/inpatientAnesthesiaWorkstation/executeAnesthesiaOrders |
| IF-IP-ANES-WS-11 | `listAnesthesiaSupplementParentOrders` | 麻醉划价父项 | POST /api/app/inpatientAnesthesiaWorkstation/listAnesthesiaSupplementParentOrders |
| IF-IP-ANES-WS-12 | `confirmAnesthesiaSupplementPricing` | 确认麻醉划价 | POST /api/app/inpatientAnesthesiaWorkstation/confirmAnesthesiaSupplementPricing |
| IF-IP-ANES-WS-13 | `queryAnesthesiaCostDetail` | 麻醉费用统计 | POST /api/app/inpatientAnesthesiaWorkstation/queryAnesthesiaCostDetail |

#### 3.1.1 编排约定

同 **AS-IP-SUR-WS-001-SDD §3.1.1**。

### 3.2 IF-IP-ANES-WS-00 / 01（已落地）

编排序列同 **AS-IP-SUR-WS-001-SDD §3.2～3.3**，差异：IF-01 默认 `SurgeryPresenceFilter.VERIFIED_SURGERY`；异常码 `InpatientAnesthesiaWorkstationConstants.EX_IP_ANES_WS_101`。

IF-01 状态口径同手术站 **§3.3 stayScope / BR-IP-SUR-WS-008**（**BR-IP-ANES-WS-008**）：默认在科四态（不含待入科）；`stayScope=NOT_IN_HOSPITAL` 仅 `DISCHARGED`。

IF-01 卡片行字段与手术站共用 `SurgeryAnesthWorkstationPatientQueueItemDto`（费用性质/险种/诊断快照/余额待结算扣减/病房/医护；见 **AS-IP-SUR-WS-001-SDD §3.3**）。

### 3.3 IF-IP-ANES-WS-02～08（目标态 · 委派手麻 AppService）

每个 IF 的 **Gate**：`CurrentPractitionerResolver#requirePractitionerId` → **Cmd**：调用 `InpatientDoctorStationSurgeryAnesthAppService` 同名方法（Request/Response 与 doctorstation.surgeryanesth 包一致，Asm 经 `InpatientDoctorStationSurgeryAnesthMapper`）。

**IF-02 Init Pre/Asm**：`anesthetistOptions` 由 `SurgeryAnesthAnesthetistOptionSupport` 装载 = 激活 `ROLE_ANESTHETIST` ∪ 有住院出诊科室的 `ROLE_DOCTOR`（局麻由术者/临床医生完成；含 `pyStr`/`wbStr`；排除 admin）；与病案首页手术行、嘱托手术同池（产品口径 **v0.34**）。

**IF-05 save 关键 Pre**：关联手术须已校；写 nested 指针，不写 basedOn。

**IF-06 sign Cmd 写库点**：麻醉 SR + 同 AR 药品签发（域事件同原手麻页）。

### 3.4 IF-IP-ANES-WS-09 / 10（目标态）

| 序号 | 阶段 | 调用 | 说明 |
| --- | --- | --- | --- |
| 1 | Gate | request 非空 | |
| 2 | Cmd | 置 `anesthesiaWorkstationVerify/Execute=true`（目标态 Request 字段） | |
| 3 | Cmd | 委派护士站校执 AppService | Pre 强制 AA 范围 |

### 3.5 IF-IP-ANES-WS-11～13（目标态）

同手术站 SDD §3.7，过滤改为 `anesthesiaStatisticsOnly=true`；读核 `NurseStationCostDetailAnesthesiaStatisticsSupport`：**`anesthesia-execute`/`anesthesia-pricing` 进**；**`nurse-pricing`/`surgery-pricing`/`surgery-execute` 不进**（**BR-IP-ANES-WS-007** / **BR-IP-CDT-022**）。

## 4. QueryService 与领域事件

麻醉签发/撤回发布 ServiceRequest/MedicationRequest 领域事件；列表投影与 **AS-IP-NUR-003-SDD** 一致。

## 5. 写库顺序

| IF | 主 Cmd | 说明 |
| --- | --- | --- |
| 06 | `ServiceRequestDomainService#sign…` + 药品签发 | 同一事务 |
| 10 | Procedure + Dispense + Charge | 同 IF-IP-EXE-02 |
| 12 | 同 IF-IP-PRC-04 | anesthesia-pricing |

## 6. 非功能性需求实现

| 项 | 落点 |
| --- | --- |
| 权限 | 菜单 V24 种子 `ROLE_ANESTHETIST` |
| 事务 | sign/withdraw/save `@Transactional` 同原手麻 AppService |

## 7. 测试要点

| 层级 | 场景 | P |
| --- | --- | --- |
| P0 | IF-01 默认已校手术 | P0 |
| P0 | IF-01 默认在科不含待入科；stayScope 可查离院 | P0 |
| P0 | IF-05 关联手术回写 | P1 |
| P0 | 护士站无麻醉 Tab 后仅本站 sign | P0 |

## 8. 变更历史

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| v1.8 | 2026-11-11 | **口径收口**：与手术/护士取房三轨互不影响；对齐 **AS v1.12** / **AS-IP-NUR-005 v2.37** |
| v1.7 | 2026-11-11 | **代码先行回写**：**BR-IP-ANES-WS-009**/划价：麻醉开药 `org_id` 与 IF-IP-PRC-01 `anesthesia-pricing` 取药模板键均=登录麻醉室；对齐 **AS v1.11** / **AS-IP-NUR-005 v2.36** |
| v1.6 | 2026-11-05 | **代码先行回写**：IF-02 `anesthetistOptions`=`ROLE_ANESTHETIST`∪住院出诊 `ROLE_DOCTOR`（拼音检索；对齐口径 v0.34 / AS v1.10） |
| v1.5 | 2026-10-29 | **代码先行回写**：IF-01 stayScope / 在科默认（同手术站 SDD v1.4、BR-IP-ANES-WS-008） |
| v1.4 | 2026-10-29 | **代码先行回写**：IF-01 诊断快照开启；余额对齐护士站（同手术站 SDD v1.3） |
| v1.3 | 2026-10-29 | **代码先行回写**：IF-13 麻醉统计再排除手术分码，与手术统计互斥 |
| v1.2 | 2026-10-29 | **代码先行回写**：IF-13 麻醉统计排除 `nurse-pricing`，仅 `anesthesia-pricing` 等麻醉分码进统计 |
| v1.1 | 2026-10-29 | **代码先行回写**：IF-01 卡片字段与手术站同源补齐 |
| v1.0 | 2026-10-29 | 初稿；00～01 对齐代码；02～13 目标态 |
