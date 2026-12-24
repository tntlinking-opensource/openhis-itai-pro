# 皮试记录报表 · 应用服务详细设计（SDD）

> **编码**：AS-RPT-017-SDD · **版本**：v1.2 · **日期**：2026-11-05  
> **编排权威**：`AS-RPT-017-皮试记录报表.md`  
> **菜单**：报表中心 · 皮试记录  
> **实现阶段口径**：**领域读侧 + 应用层已落地**（`pageSkinTestRecordReport`；`SkinTestRecordReportAppService`；前端 `skin-test-record`；菜单 V10 + `V11__as_rpt_017_skin_test_record_report_menu.sql`）

---

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| **模块** | 皮试记录报表 |
| **边界** | 只读；单列表 + 导出；无汇总 Tab；无写路径 |
| **编排权威** | AS-RPT-017 IF-RPT-STR-01～03 |
| **方法权威** | `DM-CLN-001` §6.2（目标 `pageSkinTestRecordReport`）；展示侧 Encounter/Patient/Organization/Location/Medication*/ServiceRequest/Procedure/Practitioner/CaseRecord 既有 Query |
| **严格对齐** | IF-RPT-STR-01、02、03 |
| **实现阶段口径** | **领域读侧 + 应用层已落地** |

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| **HTTP** | 一律 `POST /api/app/skinTestRecordReport/{methodName}`（Registrar，无另写 RestController） |
| **应用包** | `com.zxplat.application.report.skintestrecord` |
| **前端** | `apps/web-ele/src/views/report/skin-test-record/`；菜单挂报表中心 |
| **时间窗** | Request `dateFrom`/`dateTo` 为 `LocalDateTime`；**默认近一个月由前端组装**；后端只校验起≤止；锚 `AllergyIntolerance.recorded_date` |
| **就诊范围** | `encounterScope`：`ALL` / `AMB` / `IMP` |
| **结果筛** | `clinicalStatusCode`：空或 `ALL`=不限；`active`=阳性；`inactive`=阴性 |
| **分页** | 响应继承 `PagedResult`：`totalCount`、1-based `pageNo` |
| **登录 Gate** | `CurrentOperatorResolver#requireOperatorId` |
| **事务口径** | 纯读；无 `@Transactional` 写事务 |
| **结束时间** | 领域字段 `last_reaction_occurrence`；展示列名「结束时间」 |

---

## 2. 代码结构

### 2.1 包路径

```text
com.zxplat.application.report.skintestrecord/
  service/SkinTestRecordReportAppService.java
  request/
    LoadSkinTestRecordReportPageInitRequest.java
    PageSkinTestRecordReportRequest.java
    ExportSkinTestRecordReportRequest.java
  response/
    LoadSkinTestRecordReportPageInitResponse.java
    PageSkinTestRecordReportResponse.java
    ExportSkinTestRecordReportResponse.java
  dto/
    SkinTestRecordReportRowDto.java
  mapper/
    SkinTestRecordReportMapper.java
    SkinTestRecordReportMapperImpl.java
  support/
    SkinTestRecordReportQuerySupport.java
    SkinTestRecordReportEnricher.java

# 常量（zxplat-domain，禁止落 application/constants）
com.zxplat.domain.share.constants.SkinTestRecordReportConstants
```

### 2.2 依赖注入表

| 依赖 | 用途 |
| --- | --- |
| `CurrentOperatorResolver` | 登录 Gate（`requireOperatorId`） |
| `SkinTestRecordReportQuerySupport` | 默认当月窗；筛选项/分页校验；关键字与枚举门禁 |
| `AllergyIntoleranceQueryService` | `pageSkinTestRecordReport`（目标；AS Gap 关闭后注入） |
| `EncounterQueryService` | 就诊批量：class/busNo/organizationId/startTime；关键字反查 bus_no；主诊回落 |
| `PatientQueryService` | 人口学批量；姓名/拼音/五笔关键字反查 |
| `OrganizationQueryService` | 科室名称 enrich |
| `LocationQueryService` | 住院床位链 enrich |
| `MedicationDefinitionQueryService` | 药品名称 |
| `ServiceRequestQueryService` | companion SR → based_on 皮试药 |
| `MedicationRequestQueryService` | 开立医生 |
| `ProcedureQueryService` | companion 净剩 COMPLETED → 执行状态 |
| `PractitionerQueryService` | 执行/核对/开立姓名 |
| `CaseRecordQueryService` | 住院主诊优先（可空回落 Encounter） |
| `ReportPatientSettlementContextAssembler` | 费用性质（就诊优先账户） |
| `SkinTestRecordReportEnricher` | 行级展示装配 |
| `AnnotatedExcelExporter` | 导出 xlsx（`SkinTestRecordReportRowDto` `@Excel`） |
| `SkinTestRecordReportMapper` | Request→PageQuery；Response/分页壳 |

> 公共库 `OptionDto` 不列入包路径清单。

### 2.3 枚举、字典与值集（DM 与代码可追溯）

| 类别 | 代码实现锚点 | DM 追溯锚点 | 说明 |
| --- | --- | --- | --- |
| 皮试来源类型 | `com.zxplat.domain.share.enums.AllergyRecordType.SKIN_TEST` | `DM-CLN-001` §3.1 `type_enum`；实体 `isSkinTestSource` | BR-RPT-STR-002 |
| 临床结果（阴阳性） | `com.zxplat.domain.share.enums.ClinicalStatus`；`PageSkinTestRecordReportRequest.clinicalStatusCode` | `DM-CLN-001` §4.1.1 `clinical_status_enum` | `active`/`inactive`；筛选用 |
| 就诊类别 | `com.zxplat.domain.share.enums.EncounterClass`；`PageSkinTestRecordReportRequest.encounterScope` | `DM-ADM-002` `class_enum` | `AMB`/`IMP`；`ALL` 为报表常量 |
| 就诊范围常量 | `SkinTestRecordReportConstants.ENCOUNTER_SCOPE_ALL` / `AMB` / `IMP` | AS-RPT-017 BR-RPT-STR-003 | 领域常量已落地 |
| 结果筛全部 | `SkinTestRecordReportConstants.CLINICAL_STATUS_ALL` | AS-RPT-017 BR-RPT-STR-004 | 领域常量已落地 |
| 导出上限 | `SkinTestRecordReportConstants.EXPORT_MAX_ROWS` | AS-RPT-017 BR-RPT-STR-009 | 领域常量已落地；对齐同族报表量级 |
| 开始/结束时间字段 | `SkinTestRecordReportRowDto.recordedDate` / `lastReactionOccurrence` | `DM-CLN-001` §3.1 `recorded_date` / `last_reaction_occurrence` | 登记页「开始/结束」 |

### 2.4 领域方法白名单

| 服务 | 方法 | IF |
| --- | --- | --- |
| `AllergyIntoleranceQueryService` | `pageSkinTestRecordReport` | 02、03 |
| `EncounterQueryService` | 批量按 id 投影就诊主档（class/busNo/org/startTime 等既有批量方法） | 02、03 |
| `EncounterQueryService` | `listEncounterIdsByBusNoKeyword`（或等价 bus_no 模糊） | 02、03 |
| `EncounterQueryService` | `mapAdmissionDischargePrimaryDiagnosisByEncounterIds`（门诊/住院主诊回落） | 02、03 |
| `PatientQueryService` | 人口学批量；关键字反查 patientId 集合（姓名/拼音/五笔既有能力） | 02、03 |
| `OrganizationQueryService` | 按 id 批量名称 | 02、03 |
| `LocationQueryService` | 就诊位置链/床位名称 enrich | 02、03 |
| `MedicationDefinitionQueryService` | 按 id 批量目录名 | 02、03 |
| `ServiceRequestQueryService` | 按 id 批量取 based_on 皮试药 | 02、03 |
| `MedicationRequestQueryService` | 按 id 批量开立医师 | 02、03 |
| `ProcedureQueryService` | 按 requestId 判定净剩 COMPLETED（与护士站皮试 executedFlag 同口径） | 02、03 |
| `PractitionerQueryService` | 按 id 批量姓名 | 02、03 |
| `CaseRecordQueryService` | `mapHomepageAdmissionDischargeDiagnosisByEncounterIds`（住院主诊优先；可空） | 02、03 |

> App 层 `ReportPatientSettlementContextAssembler` 非领域白名单，列入依赖注入表。  
> **`pageSkinTestRecordReport` 已落地**（GAP-RPT-STR-001 已关）。

---

## 3. 按接口 ID 命名展开

> **先读各 IF「领域编排序列」**，按序号自上而下执行。Gate/Pre 失败不得进入后续领域读（本期无 Cmd）。

### 3.1 应用服务接口（方法白名单）

| IF | 应用服务方法（英文） | 中文方法名 | HTTP |
| --- | --- | --- | --- |
| IF-RPT-STR-01 | `loadSkinTestRecordReportPageInit` | 加载皮试记录报表页初始化 | `POST /api/app/skinTestRecordReport/loadSkinTestRecordReportPageInit` |
| IF-RPT-STR-02 | `pageSkinTestRecordReport` | 分页查询皮试记录 | `POST /api/app/skinTestRecordReport/pageSkinTestRecordReport` |
| IF-RPT-STR-03 | `exportSkinTestRecordReport` | 导出皮试记录 | `POST /api/app/skinTestRecordReport/exportSkinTestRecordReport` |

#### 3.1.1 编排约定（应用层如何实现 AS §4）

| 阶段 | 含义 | 失败时 |
| --- | --- | --- |
| **Gate** | 登录 / 参数门禁 | 不再调用后续 |
| **Pre** | 写前只读：Query 分页与批量投影 | 抛业务异常；**禁止进入 Cmd** |
| **Cmd** | 本期无 | — |
| **Asm** | Mapper / Enricher / Excel | — |

**记法**：`AllergyIntoleranceQueryService#pageSkinTestRecordReport` 表示对注入 Bean 调用。

---

### 3.2 IF-RPT-STR-01 `loadSkinTestRecordReportPageInit`（加载皮试记录报表页初始化）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| （无业务字段） | — | — | 空体占位即可 |

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `defaultDateFrom` | `LocalDateTime` | 可空；**非权威**（默认窗前端控制） |
| `defaultDateTo` | `LocalDateTime` | 可空；**非权威**（默认窗前端控制） |
| `defaultEncounterScope` | `String` | `ALL` |
| `defaultClinicalStatusCode` | `String` | `ALL` |
| `defaultPageSize` | `Integer` | 如 20 |
| `encounterScopeOptions` | `List<OptionDto>` | 全部 / 门诊 / 住院 |
| `clinicalStatusOptions` | `List<OptionDto>` | 全部 / 阳性 / 阴性 |

#### 关键校验

- 须已登录。

#### 失败码

| 码 | 条件 |
| --- | --- |
| EX-RPT-STR-101 | 未登录或初始化失败 |

#### Mapper 接口方法签名

- `toPageInitResponse(LocalDateTime defaultDateFrom, LocalDateTime defaultDateTo, Integer defaultPageSize, List<OptionDto> encounterScopeOptions, List<OptionDto> clinicalStatusOptions): LoadSkinTestRecordReportPageInitResponse`

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | `CurrentOperatorResolver#requireOperatorId` | EX-RPT-STR-101 | 未登录失败 |
| 2 | Pre | （日期默认窗） | — | **前端** `buildDefaultDateWindow`；后端 init 日期字段置空 |
| 3 | Asm | `SkinTestRecordReportMapper#toPageInitResponse` | 选项常量 + 默认窗 | 仅读路径；不下发明细 |

---

### 3.3 IF-RPT-STR-02 `pageSkinTestRecordReport`（分页查询皮试记录）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `dateFrom` | `LocalDateTime` | 是 | 皮试开始时间窗起 |
| `dateTo` | `LocalDateTime` | 是 | 窗止；≥ from |
| `encounterScope` | `String` | 是 | `ALL` / `AMB` / `IMP` |
| `clinicalStatusCode` | `String` | 否 | 空/`ALL`=不限；`active`/`inactive` |
| `patientKeyword` | `String` | 否 | 姓名/拼音/五笔/门诊住院号 |
| `pageNo` | `Integer` | 是 | ≥1 |
| `pageSize` | `Integer` | 是 | 上限见常量 |

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `content` | `List<SkinTestRecordReportRowDto>` | 当前页行 |
| `totalCount` | `Long` | 总行数 |
| `pageNo` / `pageSize` | `Integer` | 回显 |

#### DTO `SkinTestRecordReportRowDto`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `allergyRecordId` | `Long` | 皮试记录主键 |
| `encounterId` | `Long` | 就诊主键 |
| `patientId` | `Long` | 患者主键 |
| `encounterClassCode` | `String` | `AMB`/`IMP` |
| `encounterClassText` | `String` | 门诊/住院 |
| `organizationId` | `Long` | 就诊/住院科室 id |
| `organizationName` | `String` | 科室名 |
| `encounterBusNo` | `String` | 门诊号或住院号 |
| `patientName` | `String` | 姓名 |
| `genderText` | `String` | 性别 |
| `ageText` | `String` | 年龄 |
| `bedDisplay` | `String` | 床位展示；门诊空 |
| `feeNatureDisplay` | `String` | 费用性质；可空 |
| `inpatientDays` | `Integer` | 住院天数；门诊空 |
| `admissionOrVisitStartTime` | `LocalDateTime` | 入科/入院或门诊就诊开始 |
| `diagnosisText` | `String` | 主诊；可空 |
| `medicationId` | `Long` | 药品定义 id |
| `medicationName` | `String` | 药品名称 |
| `openDoctorId` | `Long` | 开立医生 id；可空 |
| `openDoctorName` | `String` | 开立医生姓名；可空 |
| `executedFlag` | `Boolean` | 皮试检查是否已执行；可空 |
| `executedStatusText` | `String` | 已执行/未执行；可空 |
| `lotNumber` | `String` | 批号 |
| `clinicalStatusCode` | `String` | 临床状态 code |
| `clinicalStatusText` | `String` | 阳/阴等 |
| `practitionerId` | `Long` | 执行护士 id |
| `practitionerName` | `String` | 执行护士 |
| `checkPractitionerId` | `Long` | 核对护士 id |
| `checkPractitionerName` | `String` | 核对护士 |
| `recordedDate` | `LocalDateTime` | 开始时间 |
| `lastReactionOccurrence` | `LocalDateTime` | 结束时间；可空 |
| `description` | `String` | 反应描述（备注） |
| `requestId` | `Long` | 皮试检查 SR id（锚定） |
| `medicationRequestId` | `Long` | 皮试药 Request id；可空 |

#### 关键校验

- `dateFrom`/`dateTo` 非空且 `dateTo ≥ dateFrom`
- `encounterScope` ∈ {ALL, AMB, IMP}
- `clinicalStatusCode` 空/`ALL`/`active`/`inactive`
- 分页合法

#### 失败码

| 码 | 条件 |
| --- | --- |
| EX-RPT-STR-102 | 条件非法 |
| EX-RPT-STR-103 | 查询失败 |

#### Mapper 接口方法签名

- `toPageQuery(PageSkinTestRecordReportRequest request, List<Long> resolvedPatientIds, List<Long> resolvedEncounterIdsByBusNo): SkinTestRecordReportPageQuery`（领域 Query 目标态；`resolved*` 由 Support 预写，可空表示不按该维收窄）
- `toPageResponse(PagedResult<…> page, List<SkinTestRecordReportRowDto> rows): PageSkinTestRecordReportResponse`

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | `CurrentOperatorResolver#requireOperatorId` | EX-RPT-STR-101 | — |
| 2 | Gate | `SkinTestRecordReportQuerySupport#assertQueryWindow` / `#assertPageWindow` | Request | 失败 → EX-RPT-STR-102 |
| 3 | Pre | `SkinTestRecordReportQuerySupport#resolvePatientKeywordScopes` | `patientKeyword` | 若关键字空：跳至步骤 5，且不写 patient/encounter 收窄集合；若非空：并行解析姓名拼音五笔 patientId 与 bus_no encounterId |
| 4 | Pre | `PatientQueryService` 关键字反查 + `EncounterQueryService#listEncounterIdsByBusNoKeyword` | keyword | 两路 id 并集语义由领域 PageQuery 消费（OR）；均空且关键字非空 → 直接空页（跳至步骤 9 Asm 空列表） |
| 5 | Pre | `SkinTestRecordReportMapper#toPageQuery` | Request + resolved scopes | 写入时间窗、scope、clinicalStatus、分页 |
| 6 | Pre | `AllergyIntoleranceQueryService#pageSkinTestRecordReport` | PageQuery | **仅读**；皮试来源 + 软删过滤；排序 recorded_date desc |
| 7 | Pre | 批量 Encounter / Patient / Org / Location / MedicationDefinition / ServiceRequest / MedicationRequest / Procedure / Practitioner / CaseRecord / 费用性质 | 本页锚定 id | Enricher 内调用；禁止 N+1 |
| 8 | Asm | `SkinTestRecordReportEnricher#enrichRows` | 页内行 | 装配 BR-RPT-STR-008 展示列；门诊床位/住院天数空 |
| 9 | Asm | `SkinTestRecordReportMapper#toPageResponse` | — | 仅读路径 |

---

### 3.4 IF-RPT-STR-03 `exportSkinTestRecordReport`（导出皮试记录）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `dateFrom` / `dateTo` | `LocalDateTime` | 是 | 同 02 |
| `encounterScope` | `String` | 是 | 同 02 |
| `clinicalStatusCode` | `String` | 否 | 同 02 |
| `patientKeyword` | `String` | 否 | 同 02 |

> 无 pageNo/pageSize；或忽略分页。

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `fileName` | `String` | 如 `皮试记录报表_yyyy-MM-dd-yyyy-MM-dd.xlsx` |
| `contentType` | `String` | spreadsheet MIME |
| `body` | `byte[]` | 文件 |
| `rowCount` | `Integer` | 导出行数 |
| `truncated` | `Boolean` | 触达 `EXPORT_MAX_ROWS` 时 true |

#### 关键校验

- 同 IF-02 日期与筛选项（无分页校验）。

#### 失败码

| 码 | 条件 |
| --- | --- |
| EX-RPT-STR-102 | 条件非法 |
| EX-RPT-STR-104 | 导出运行时失败；**触顶截断不抛本码** |

#### Mapper / Excel

- 导出行复用 `SkinTestRecordReportRowDto`（含 `@Excel` 列）。
- Excel 列至少覆盖 AS BR-RPT-STR-008 所列展示项。

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | `CurrentOperatorResolver#requireOperatorId` | EX-RPT-STR-101 | — |
| 2 | Gate | `SkinTestRecordReportQuerySupport#assertQueryWindow` | Request | EX-RPT-STR-102 |
| 3 | Pre | 同 IF-02 序号 3～5（关键字 scope + toPageQuery） | — | 导出 pageSize=`EXPORT_PAGE_SIZE` |
| 4 | Pre | 循环 `AllergyIntoleranceQueryService#pageSkinTestRecordReport` | 直至空或达 `EXPORT_MAX_ROWS` | 触顶 → `truncated=true` 仍出文件 |
| 5 | Pre | 各批 Enrich 依赖批量查询 | 同 IF-02 序号 7 | — |
| 6 | Asm | `SkinTestRecordReportEnricher#enrichRows` + `AnnotatedExcelExporter` | — | 写 xlsx；响应含 `truncated` |

---

## 4. QueryService 与领域事件

| 读侧 | 语义 |
| --- | --- |
| `AllergyIntoleranceQueryService#pageSkinTestRecordReport` | **已落地**（DM-CLN-001 §6.2.3）：按 `recorded_date` 窗、就诊类 EXISTS、阴阳性、患者/业务号关键字 scope 分页；仅皮试来源未删记录；投影见 `SkinTestRecordReportLineQueryModel` |
| 展示侧批量 Query | 见 §2.4；事件后最终一致即可 |

**本期无领域写事件。**

---

## 5. 写库顺序（核心写接口视角）

### 5.1 Cmd 落库顺序一览

| IF | App 方法 | Cmd | 说明 |
| --- | --- | --- | --- |
| 01～03 | 全部 | — | **本期无写库** |

### 5.2 事务边界 / 失败回滚

| 项 | 约定 |
| --- | --- |
| 事务 | 无写事务 |
| 失败 | 抛业务异常；无部分写入 |

---

## 6. 非功能性需求实现（收敛为承诺表）

### 6.1 幂等性

| 项 | 内容 |
| --- | --- |
| 代码位置（必须） | `SkinTestRecordReportAppService` 各只读方法 |
| 关联步骤 | §3.2～3.4 全序列 |
| 承诺 | 重复查询/导出无写副作用 |

### 6.2 并发控制

| 项 | 内容 |
| --- | --- |
| 代码位置（必须） | QueryService 读已提交 |
| 关联步骤 | §3.3 序号 6～7 |
| 承诺 | 无悲观锁；允许相对登记写短暂滞后 |

### 6.3 重试与容错

| 项 | 内容 |
| --- | --- |
| 代码位置（必须） | EX-RPT-STR-101/103/104 |
| 关联步骤 | 各 IF 失败码 |
| 承诺 | 可重试查询/导出；参数非法不可蒙混重试 |

### 6.4 数据脱敏

| 项 | 内容 |
| --- | --- |
| 代码位置（必须） | `SkinTestRecordReportRowDto` 人口学字段 |
| 关联步骤 | §3.3 序号 8 |
| 承诺 | 按院点报表脱敏策略（若有）；本期不额外扩证件号 |

### 6.5 审计日志

| 项 | 内容 |
| --- | --- |
| 代码位置（必须） | 可选访问/导出日志 |
| 关联步骤 | Gate；§3.4 序号 6 |
| 承诺 | 无写审计；导出可记操作者与行数 |

**导出行上限**：`SkinTestRecordReportConstants.EXPORT_MAX_ROWS`（建议 50000，与同族报表对齐）；触顶截断并回 `truncated=true`。

---

## 7. 测试要点

### 7.1 功能测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 默认当月窗 init | 应用 | 单测 Support | P0 |
| 同就诊多皮试行分页 | 应用/领域 | 集成 | P0 |
| AMB/IMP/ALL 筛选 | 领域 | 集成 | P0 |
| 阳/阴筛选 | 领域 | 集成 | P0 |
| 姓名/拼音/业务号关键字 | 应用 | 集成 | P0 |
| 门诊空床位与住院天数 | 应用 Enrich | 单测 | P1 |
| 导出同筛与空表头 | 应用 | 集成 | P0 |

### 7.2 非功能测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 月窗分页时延 | 集成 | 手工/压测 | P1 |
| 导出触顶 truncated | 应用 | 单测 | P1 |

### 7.3 查询结果一致性

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 与护士站已登记结果同记录可读 | 集成 | 对照皮试 Tab | P0 |
| 软删记录不可见 | 领域 | 单测 | P0 |

### 7.4 集成测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| IF-01～03 主路径联调 | 端到端 | 手工/自动化 | P0 |

### 7.5 测试缺口跟踪

| 项 | 说明 |
| --- | --- |
| 应用层未落地 | 阻塞端到端 IF-02/03；领域分页已可用 |

---

## 8. 变更历史

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| v1.2 | 2026-11-05 | 应用层/前端/菜单落地；包 `report/skintestrecord` |
| v1.1 | 2026-11-05 | 领域 `pageSkinTestRecordReport` 已落地；应用层仍目标态 |
| v1.0 | 2026-11-05 | 首版目标态：init/分页/导出；§2.3 双锚；白名单含目标 `pageSkinTestRecordReport`；依赖 AS Gap 关闭后成码 |
