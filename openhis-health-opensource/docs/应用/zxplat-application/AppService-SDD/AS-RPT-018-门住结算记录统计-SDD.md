# 门住结算记录统计 · 应用服务详细设计（SDD）

> **编码**：AS-RPT-018-SDD · **版本**：v1.4.7 · **日期**：2026-11-10  
> **编排权威**：`AS-RPT-018-门住结算记录统计.md`  
> **菜单**：报表中心 · 门诊结算记录统计 / 出院病人费用统计  
> **实现阶段口径**：**领域 + 应用层 + 前端 + 菜单已落地**（`SettlementRecordReportAppService`；`views/report/settlement-record/`；`V12__as_rpt_018_settlement_record_report_menu.sql`）

---

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| **模块** | 门住结算记录统计 |
| **边界** | 只读；门住两入口共用 AppService；按就诊组分页 + 小计 + 导出；无写路径；无交账过滤 |
| **编排权威** | AS-RPT-018 IF-RPT-SSL-01～03 |
| **方法权威** | `DM-FIN-002` §6.2 目标 `pageSettlementRecordLedger`；展示侧 Encounter/Patient/Organization/Practitioner/CaseRecord 既有 Query；金额复用日结 Shared Support（应用层） |
| **严格对齐** | IF-RPT-SSL-01、02、03 |
| **实现阶段口径** | **已落地**（init/分页/导出；Enricher/Subtotal/AmountAssembler） |

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| **HTTP** | 一律 `POST /api/app/settlementRecordReport/{methodName}`（Registrar，无另写 RestController） |
| **应用包** | `com.zxplat.application.report.settlementrecord` |
| **前端** | `apps/web-ele/src/views/report/settlement-record/`；门诊/住院两路由，传死 `reportScope` |
| **时间窗** | Request `dateFrom`/`dateTo` 为 `LocalDateTime`；**默认近一个月由前端组装**；后端只校验起≤止；锚 `PaymentReconciliation.billDate` |
| **报表范围** | `reportScope`：`AMB` / `IMP` |
| **行类型** | `rowKind`：`SETTLEMENT`（真结算）/ `SUBTOTAL`（就诊小计伪行）/ `TOTAL`（仅导出行表尾） |
| **分页** | 按**就诊组**分页；响应继承 `PagedResult`：`totalCount`=命中就诊组数；1-based `pageNo` |
| **登录 Gate** | `CurrentOperatorResolver#requireOperatorId` |
| **事务口径** | 纯读；无 `@Transactional` 写事务 |

---

## 2. 代码结构

### 2.1 包路径

```text
com.zxplat.application.report.settlementrecord/
  service/SettlementRecordReportAppService.java
  request/
    LoadSettlementRecordReportPageInitRequest.java
    PageSettlementRecordReportRequest.java
    ExportSettlementRecordReportRequest.java
  response/
    LoadSettlementRecordReportPageInitResponse.java
    PageSettlementRecordReportResponse.java
    ExportSettlementRecordReportResponse.java
  dto/
    SettlementRecordReportRowDto.java
    SettlementRecordReportAmountBlockDto.java
  mapper/
    SettlementRecordReportMapper.java
    SettlementRecordReportMapperImpl.java
  support/
    SettlementRecordReportQuerySupport.java
    SettlementRecordReportEnricher.java
    SettlementRecordReportAmountAssembler.java
    SettlementRecordReportConsultationMergeSupport.java
    SettlementRecordReportSubtotalAssembler.java

# 常量（zxplat-domain，禁止落 application/constants）
com.zxplat.domain.share.constants.SettlementRecordReportConstants
```

### 2.2 依赖注入表

| 依赖 | 用途 |
| --- | --- |
| `CurrentOperatorResolver` | 登录 Gate（`requireOperatorId`） |
| `SettlementRecordReportQuerySupport` | 窗/筛/分页校验；关键字 scope；工伤排除辅助 |
| `PaymentReconciliationQueryService` | `pageSettlementRecordLedger` |
| `EncounterQueryService` | 就诊批量：busNo/org/start/end/class；关键字 bus_no；展示医生参与者；主诊 |
| `PatientQueryService` | 人口学批量；姓名/拼音/五笔关键字 |
| `OrganizationQueryService` | 科室名称 |
| `PractitionerQueryService` | 医生姓名 |
| `ConditionDefinitionQueryService` | 主诊目录名 |
| `CaseRecordQueryService` | 住院首页出院主诊（诊断列权威） |
| `ContractExpenseNatureAssembler` | 费用性质展示；工伤合同判定（排除） |
| `DailySettlementFinTypeAmountLoader` + `SettlementRecordReportAmountAssembler` | payment 一次装 `fin_payment_rec_static` 净额（不摊折后） |
| `PaymentRecDetail` 渠道（AmountAssembler） | 统筹/个账/现金类；大病等细项本期多为 0 |
| `ReportPatientSettlementContextAssembler` | 费用性质/人员类别补充 |
| `SettlementRecordReportEnricher` | 四块列装配（医生/诊断口径见 AS §1.3） |
| `SettlementRecordReportConsultationMergeSupport` | 剔全空行（016）+ 剔纯挂号收退组（017）+ 诊查费并入实质结算（012） |
| `SettlementRecordReportSubtotalAssembler` | 就诊小计伪行 |
| `AnnotatedExcelExporter` | 导出 xlsx |
| `SettlementRecordReportMapper` | Request→PageQuery；Response 壳 |

> 公共库 `OptionDto` 不列入包路径清单。  
> 日结 Mapper 本体不注入本报表；只复用 **shared/financial** 已抽 Support，禁止复制粘贴整份日结 AppService。

### 2.3 枚举、字典与值集（DM 与代码可追溯）

| 类别 | 代码实现锚点 | DM 追溯锚点 | 说明 |
| --- | --- | --- | --- |
| 支付状态 | `com.zxplat.domain.share.enums.PaymentStatus`；纳入 `SUCCESS`/`REFUNDED` | `DM-FIN-002` §3/§5 支付状态 | BR-RPT-SSL-004 |
| 就诊类别 / 报表范围 | `com.zxplat.domain.share.enums.EncounterClass`；`PageSettlementRecordReportRequest.reportScope` | `DM-ADM-002` `class_enum` | `AMB`/`IMP` |
| 报表范围常量 | `SettlementRecordReportConstants.REPORT_SCOPE_AMB` / `IMP` | AS-RPT-018 BR-RPT-SSL-003 | 领域常量已落地 |
| 行类型 | `SettlementRecordReportConstants.ROW_KIND_SETTLEMENT` / `SUBTOTAL` / `TOTAL`；`SettlementRecordReportRowDto.rowKind` | AS-RPT-018 BR-RPT-SSL-008 | 常量已落地；DTO 字段应用层待生成 |
| 财务类别字典 | `SettlementRecordReportAmountBlockDto.finTypeAmountMap` 键=`fin_type_code` | `DM-ADM-010` `type_code` / fin_type 字典；日结 `DailySettlementSharedConstants` 归并规则 | BR-RPT-SSL-006；`1011→1012`；排除 `9999`；应用层 DTO 待生成 |
| 体检排除 | `SettlementRecordLedgerCriteriaSupport` NOT EXISTS Encounter.class=PE | `DM-FIN-002` §6.2.21；日结剔除体检精神 | BR-RPT-SSL-005；领域已落地 |
| 工伤排除 | `ContractExpenseNatureAssembler` 工伤 category 判定 | 合同 category / 日结 BR-OP-DCL-030 同源 | BR-RPT-SSL-005；应用层过滤 |
| 导出上限 | `SettlementRecordReportConstants.EXPORT_MAX_ROWS` | AS-RPT-018 BR-RPT-SSL-011 | 领域常量已落地；按结算行计 |
| 账单日字段 | `PageSettlementRecordReportRequest.dateFrom` / `dateTo` | `DM-FIN-002` §3 `bill_date` | BR-RPT-SSL-002 |

### 2.4 领域方法白名单

| 服务 | 方法 | IF |
| --- | --- | --- |
| `PaymentReconciliationQueryService` | `pageSettlementRecordLedger` | 02、03 |
| `EncounterQueryService` | 批量按 id 投影就诊主档（busNo/org/start/end/class 等既有批量方法） | 02、03 |
| `EncounterQueryService` | `listEncounterIdsByBusNoKeyword`（或等价 bus_no 模糊） | 02、03 |
| `EncounterQueryService` | `mapAdmissionDischargePrimaryDiagnosisByEncounterIds`（主诊回落） | 02、03 |
| `PatientQueryService` | 人口学批量；关键字反查 patientId 集合 | 02、03 |
| `OrganizationQueryService` | 按 id 批量名称 | 02、03 |
| `PractitionerQueryService` | 按 id 批量姓名 | 02、03 |
| `CaseRecordQueryService` | `mapHomepageAdmissionDischargeDiagnosisByEncounterIds`（住院出院主诊；可空） | 02、03 |

> App 层日结 Shared Support / Enricher / SubtotalAssembler **非**领域白名单，列入依赖注入表。  
> **`pageSettlementRecordLedger` 已落地**（GAP-RPT-SSL-001 已关）。

---

## 3. 按接口 ID 命名展开

> **先读各 IF「领域编排序列」**，按序号自上而下执行。Gate/Pre 失败不得进入后续领域读（本期无 Cmd）。

### 3.1 应用服务接口（方法白名单）

| IF | 应用服务方法（英文） | 中文方法名 | HTTP |
| --- | --- | --- | --- |
| IF-RPT-SSL-01 | `loadSettlementRecordReportPageInit` | 加载结算记录报表页初始化 | `POST /api/app/settlementRecordReport/loadSettlementRecordReportPageInit` |
| IF-RPT-SSL-02 | `pageSettlementRecordReport` | 分页查询结算记录台账 | `POST /api/app/settlementRecordReport/pageSettlementRecordReport` |
| IF-RPT-SSL-03 | `exportSettlementRecordReport` | 导出结算记录台账 | `POST /api/app/settlementRecordReport/exportSettlementRecordReport` |

#### 3.1.1 编排约定（应用层如何实现 AS §4）

| 阶段 | 含义 | 失败时 |
| --- | --- | --- |
| **Gate** | 登录 / 参数门禁 | 不再调用后续 |
| **Pre** | 只读：Query 分页与批量投影、金额预载 | 抛业务异常；**禁止进入 Cmd** |
| **Cmd** | 本期无 | — |
| **Asm** | Mapper / Enricher / Subtotal / Excel | — |

**记法**：`PaymentReconciliationQueryService#pageSettlementRecordLedger` 表示对注入 Bean 调用。

---

### 3.2 IF-RPT-SSL-01 `loadSettlementRecordReportPageInit`（加载结算记录报表页初始化）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `reportScope` | `String` | 是 | `AMB` / `IMP`（菜单入口传入） |

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `reportScope` | `String` | 回显 |
| `defaultDateFrom` | `LocalDateTime` | 可空；**非权威** |
| `defaultDateTo` | `LocalDateTime` | 可空；**非权威** |
| `defaultPageSize` | `Integer` | 如 20 |
| `organizationOptions` | `List<OptionDto>` | 科室下拉；可空列表 |
| `practitionerOptions` | `List<OptionDto>` | 医生下拉；可空列表 |
| `contractCategoryOptions` | `List<OptionDto>` | 自费/省医保/市医保（前端多选） |
| `insutypeGroupOptions` | `List<OptionDto>` | 职工/居民（前端多选） |

#### 关键校验

- 须已登录；`reportScope` ∈ {AMB, IMP}。

#### 失败码

| 码 | 条件 |
| --- | --- |
| EX-RPT-SSL-101 | 未登录或初始化失败 |
| EX-RPT-SSL-102 | `reportScope` 非法 |

#### Mapper 接口方法签名

- `toPageInitResponse(..., organizationOptions, practitionerOptions, contractCategoryOptions, insutypeGroupOptions): LoadSettlementRecordReportPageInitResponse`

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | `CurrentOperatorResolver#requireOperatorId` | EX-RPT-SSL-101 | 未登录失败 |
| 2 | Gate | `SettlementRecordReportQuerySupport#assertReportScope` | `reportScope` | 非法 → EX-RPT-SSL-102 |
| 3 | Pre | `OrganizationQueryService` / `PractitionerQueryService` 选项装载 | 租户内有效科室/医生 | 仅读；可返回空列表 |
| 4 | Asm | `SettlementRecordReportMapper#toPageInitResponse` | 选项 + 默认页大小 | 日期字段置空；仅读路径 |

---

### 3.3 IF-RPT-SSL-02 `pageSettlementRecordReport`（分页查询结算记录台账）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `reportScope` | `String` | 是 | `AMB` / `IMP` |
| `dateFrom` | `LocalDateTime` | 是 | 结算时间窗起 |
| `dateTo` | `LocalDateTime` | 是 | 窗止；≥ from |
| `organizationIds` | `List<Long>` | 否 | 就诊科室多选；空=不限 |
| `practitionerId` | `Long` | 否 | 医生；空=不限；按展示医生维（参与者角色 ∪ 支付头回落） |
| `patientKeyword` | `String` | 否 | 姓名/拼音/五笔/门诊住院号 |
| `contractCategories` | `List<String>` | 否 | 费用性质多选：`SELF_CHARGE`/`PROVINCIAL_INSURANCE`/`MUNICIPAL_INSURANCE`；含自费时另命中空合同号 |
| `insutypeGroups` | `List<String>` | 否 | 人员类别多选：`EMPLOYEE`/`RESIDENT` |
| `pageNo` | `Integer` | 是 | ≥1 |
| `pageSize` | `Integer` | 是 | 上限见常量 |

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `content` | `List<SettlementRecordReportRowDto>` | 当前页行（含条件小计伪行） |
| `totalCount` | `Long` | 命中**就诊组**总数 |
| `pageNo` / `pageSize` | `Integer` | 回显 |
| `footer` | `SettlementRecordReportAmountBlockDto` | **v1.4**：当前筛选**全窗**结算行合计（工伤排除后；不含小计；与翻页无关）；与导出 TOTAL 同口径 |

#### DTO `SettlementRecordReportRowDto`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `rowKind` | `String` | `SETTLEMENT` / `SUBTOTAL` |
| `paymentId` | `Long` | 结算主键；小计行空 |
| `encounterId` | `Long` | 就诊主键 |
| `patientId` | `Long` | 患者主键 |
| `seqNo` | `Integer` | 页内展示序号（结算行递增；小计可空或同组标记） |
| `encounterBusNo` | `String` | 门诊号或住院号 |
| `patientName` | `String` | 姓名；小计行可写「小计」 |
| `genderText` | `String` | 性别；小计空 |
| `ageText` | `String` | 年龄；小计空 |
| `idCardNo` | `String` | 身份证号；小计空 |
| `phone` | `String` | 电话；小计空 |
| `organizationId` | `Long` | 科室 id |
| `organizationName` | `String` | 科室名 |
| `doctorId` | `Long` | 医生 id；可空 |
| `doctorName` | `String` | 医生名；可空 |
| `feeNatureDisplay` | `String` | 费用性质（省/市医保等合同分类）；可空 |
| `personnelTypeDisplay` | `String` | 人员类别（职工/居民）；可空 |
| `diagnosisText` | `String` | 门诊主诊 / 住院病案首页出院主诊（无则回落就诊出院主诊）；可空 |
| `visitStartTime` | `LocalDateTime` | 门诊就诊开始；住院可与入院同值或空按 BR-RPT-SSL-009 |
| `admissionTime` | `LocalDateTime` | 入院时间；门诊空 |
| `dischargeTime` | `LocalDateTime` | 出院时间；门诊空 |
| `settlementTime` | `LocalDateTime` | 结算时间=`billDate`；小计可取组内最晚 |
| `paymentBusNo` | `String` | 结算单号；小计空 |
| `paymentStatusCode` | `String` | SUCCESS/REFUNDED；小计空 |
| `amounts` | `SettlementRecordReportAmountBlockDto` | 费用分项 + 医保支付块 |

#### DTO `SettlementRecordReportAmountBlockDto`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `finTypeAmountMap` | `Map<String, BigDecimal>` | `fin_type_code`→static 净额（本期不摊行优惠）；展示列由字典序展开 |
| `westernMedicineAmount` | `BigDecimal` | 西药（含外购归并）；便于 Excel 定列 |
| `chinesePatentMedicineAmount` | `BigDecimal` | 中成药 |
| `chineseHerbalMedicineAmount` | `BigDecimal` | 中草药 |
| `examinationAmount` | `BigDecimal` | 检查费 |
| `laboratoryAmount` | `BigDecimal` | 化验费 |
| `treatmentAmount` | `BigDecimal` | 治疗费 |
| `diagnosisFeeAmount` | `BigDecimal` | 诊查费（含 1011→1012） |
| `nursingAmount` | `BigDecimal` | 护理费 |
| `bedAmount` | `BigDecimal` | 床位费 |
| `materialAmount` | `BigDecimal` | 材料费 |
| `oxygenAmount` | `BigDecimal` | 输氧费 |
| `procedureAmount` | `BigDecimal` | 处置费 |
| `anesthesiaAmount` | `BigDecimal` | 麻醉费 |
| `surgeryAmount` | `BigDecimal` | 手术费 |
| `bloodTransfusionAmount` | `BigDecimal` | 输血费 |
| `transportAmount` | `BigDecimal` | 转运费；无则 0 |
| `connectionAmount` | `BigDecimal` | 联接费；无则 0 |
| `otherAmount` | `BigDecimal` | 其他费 |
| `totalCostAmount` | `BigDecimal` | 费用合计（static 净额代数和，排除 9999） |
| `insuranceFundAmount` | `BigDecimal` | 统筹/医保负担 |
| `insuranceAccountAmount` | `BigDecimal` | 账户支付 |
| `cashPayAmount` | `BigDecimal` | 现金类（微信/支付宝/银行卡等）+ 未单列渠道；**不含** `DEPOSIT_OFFSET` |
| `criticalIllnessAmount` | `BigDecimal` | 大病支付 |
| `civilServantSubsidyAmount` | `BigDecimal` | 公务员补助；无则 0 |
| `medicalAssistanceAmount` | `BigDecimal` | 医疗补助；无则 0 |
| `personalOutOfPocketAmount` | `BigDecimal` | 个人自付；无则 0 |
| `otherPayAmount` | `BigDecimal` | 其他支付；无则 0 |
| `depositAmount` | `BigDecimal` | 预交金=`DEPOSIT_OFFSET` 代数和（与现金分列；退费带符号）；页脚/小计单独合计 |
| `discountAmount` | `BigDecimal` | 打折优惠（支付头 cashier_discount；退费取负） |

#### 关键校验

- `dateFrom`/`dateTo` 非空且 `dateTo ≥ dateFrom`
- `reportScope` ∈ {AMB, IMP}
- 分页合法

#### 失败码

| 码 | 条件 |
| --- | --- |
| EX-RPT-SSL-102 | 条件非法 |
| EX-RPT-SSL-103 | 查询失败 |
| EX-RPT-SSL-104 | fin_type 快照缺失无法装配 |

#### Mapper 接口方法签名

- `toPageQuery(PageSettlementRecordReportRequest request): SettlementRecordLedgerPageQuery`（关键字 scope 由 `QuerySupport#preparePatientKeywordScopes` 写入）
- `toEmptyPageResponse(pageNo, pageSize, zeroFooter): PageSettlementRecordReportResponse`
- `toPageResponse(List<SettlementRecordReportRowDto> rows, SettlementRecordReportAmountBlockDto footer, Page<?> page): PageSettlementRecordReportResponse`

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | `CurrentOperatorResolver#requireOperatorId` | EX-RPT-SSL-101 | — |
| 2 | Gate | `SettlementRecordReportQuerySupport#assertQueryWindow` / `#assertPageWindow` | Request | 失败 → EX-RPT-SSL-102 |
| 3 | Pre | `SettlementRecordReportQuerySupport#resolvePatientKeywordScopes` | `patientKeyword` | 若关键字空：跳至步骤 5；若非空：解析 patientId 与 bus_no encounterId |
| 4 | Pre | `PatientQueryService` 关键字反查 + `EncounterQueryService#listEncounterIdsByBusNoKeyword` | keyword | 两路 OR；均空且关键字非空 → 空页（跳至步骤 12 Asm） |
| 5 | Pre | `SettlementRecordReportMapper#toPageQuery` | Request + scopes | 写入 bill_date 窗、reportScope、org/doctor、分页 |
| 6 | Pre | `PaymentReconciliationQueryService#pageSettlementRecordLedger` | PageQuery | **仅读**；SUCCESS∪REFUNDED；排除体检；与交账无关；按就诊组分页 |
| 7 | Pre | `ContractExpenseNatureAssembler` 批量工伤判定 | 本页 payment.contract | **若工伤**：剔除该 payment 后重建组；组内结算变 0 则组消失（不回填上一页） |
| 8 | Pre | `AmountAssembler#mapAmountBlocksByLines` 一次装 `fin_payment_rec_static` 净额（不摊折后） | paymentIds | 缺快照 → EX-RPT-SSL-104；禁止按行循环 |
| 9 | Pre | 同批装 `PaymentRecDetail` 渠道代数和 | paymentIds | 统筹/个账/现金；大病等细项本期多为 0 |
| 10a | Pre | `ConsultationMergeSupport#stripBlankSettlements` | 本页组 + 金额 Map | 费用/支付全空行剔除（零元挂号）；组空则丢弃 |
| 10b | Pre | `ConsultationMergeSupport#stripConsultationFeeOnlyRefundGroups` | 剔空后组 + 金额 Map | 仅挂号诊查费且含退整组丢弃；只收挂号费保留 |
| 10 | Pre | `ConsultationMergeSupport#mergeConsultationFeeOnlyPayments` | 剔收退后组 + 金额 Map | 纯诊查费并入最早实质结算 |
| 11 | Pre | 批量 Encounter / Patient / Org / Practitioner / 主诊目录 / CaseRecord / 费用性质 | 本页锚定 id | Enricher 内调用；禁止 N+1；预交金已在金额块 |
| 12 | Asm | `SettlementRecordReportEnricher#enrichSettlementRows` + `SubtotalAssembler#insertSubtotals` | 归并后结算行 | 四块列；医生/诊断口径见 AS；同就诊 ≥2 插 `SUBTOTAL` |
| 13 | Pre | `PaymentReconciliationQueryService#listSettlementRecordLedgerLines` + `sumWindowFooterAmounts` | 同筛选一次装支付投影；金额按 `WINDOW_FOOTER_AMOUNT_CHUNK_SIZE` 分片 | footer=**全窗**代数和；禁就诊组 GROUP BY 翻页扫窗 |
| 14 | Asm | `SettlementRecordReportMapper#toPageResponse` | rows + footer | 页脚与翻页无关 |

---

### 3.4 IF-RPT-SSL-03 `exportSettlementRecordReport`（导出结算记录台账）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `reportScope` | `String` | 是 | 同 02 |
| `dateFrom` / `dateTo` | `LocalDateTime` | 是 | 同 02 |
| `organizationIds` | `List<Long>` | 否 | 同 02（科室多选） |
| `practitionerId` | `Long` | 否 | 同 02 |
| `patientKeyword` | `String` | 否 | 同 02 |
| `contractCategories` | `List<String>` | 否 | 同 02（费用性质多选） |
| `insutypeGroups` | `List<String>` | 否 | 同 02（人员类别多选） |

> 无 pageNo/pageSize；或忽略分页。

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `fileName` | `String` | 如 `门诊结算记录统计_yyyy-MM-dd-yyyy-MM-dd.xlsx` / `出院病人费用统计明细_…` |
| `contentType` | `String` | spreadsheet MIME |
| `body` | `byte[]` | 文件 |
| `rowCount` | `Integer` | 导出行数（结算行 + 表尾合计；**不含**就诊小计） |
| `truncated` | `Boolean` | 触达 `EXPORT_MAX_ROWS`（结算行）时 true |

#### 关键校验

- 同 IF-02 日期与筛选项（无分页校验）。

#### 失败码

| 码 | 条件 |
| --- | --- |
| EX-RPT-SSL-102 | 条件非法 |
| EX-RPT-SSL-104 | fin_type 快照缺失 |
| EX-RPT-SSL-105 | 导出运行时失败；**触顶截断不抛本码** |

#### Mapper / Excel

- 导出行复用 `SettlementRecordReportRowDto`（含 `@Excel`；`finType` 定列 + 医保列；门住可用同一 DTO，门诊空列入院出院预缴）。
- 末行 `rowKind=TOTAL` 表尾合计。

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | `CurrentOperatorResolver#requireOperatorId` | EX-RPT-SSL-101 | — |
| 2 | Gate | `SettlementRecordReportQuerySupport#assertQueryWindow` | Request | EX-RPT-SSL-102 |
| 3 | Pre | 同 IF-02 序号 3～5（关键字 scope + toPageQuery） | — | 导出 pageSize=`EXPORT_PAGE_SIZE`（就诊组） |
| 4 | Pre | 循环 `PaymentReconciliationQueryService#pageSettlementRecordLedger` | 直至空或结算行达 `EXPORT_MAX_ROWS` | 触顶 → `truncated=true` 仍出文件 |
| 5 | Pre | 各批：工伤排除 + static/医保一次预载 + 身份批量 | 同 IF-02 序号 7～10 | — |
| 6 | Asm | Enrich + 表尾 TOTAL + `AnnotatedExcelExporter` | 结算行列表 | **不插**就诊小计；写 xlsx；响应含 `truncated` |

---

## 4. QueryService 与领域事件

| 读侧 | 语义 |
| --- | --- |
| `PaymentReconciliationQueryService#pageSettlementRecordLedger` | **已落地**（DM-FIN-002 §6.2.21）：按 `bill_date` 闭窗、`AMB`/`IMP`、SUCCESS∪REFUNDED、与交账无关、排除体检 Encounter；**按 encounter 组分页**；组内 payment 按 billDate 倒序；附本页 payment 投影 |
| 展示侧批量 Query | 见 §2.4；事件后最终一致即可 |
| 金额 Support | 应用层复用日结 shared；不新增领域写 |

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
| 代码位置（必须） | `SettlementRecordReportAppService` 各只读方法 |
| 关联步骤 | §3.2～3.4 全序列 |
| 承诺 | 重复查询/导出无写副作用 |

### 6.2 并发控制

| 项 | 内容 |
| --- | --- |
| 代码位置（必须） | QueryService 读已提交 |
| 关联步骤 | §3.3 序号 6～10 |
| 承诺 | 无悲观锁；允许相对收费写短暂滞后 |

### 6.3 重试与容错

| 项 | 内容 |
| --- | --- |
| 代码位置（必须） | EX-RPT-SSL-101/103/104/105 |
| 关联步骤 | 各 IF 失败码 |
| 承诺 | 可重试查询/导出；参数非法不可蒙混重试 |

### 6.4 数据脱敏

| 项 | 内容 |
| --- | --- |
| 代码位置（必须） | `SettlementRecordReportRowDto.idCardNo` / `phone` |
| 关联步骤 | §3.3 序号 11 |
| 承诺 | 按院点报表脱敏策略（若有）；证件/电话完整导出需权限策略时另定，本期默认与费用明细同族 |

### 6.5 审计日志

| 项 | 内容 |
| --- | --- |
| 代码位置（必须） | 可选访问/导出日志 |
| 关联步骤 | Gate；§3.4 序号 6 |
| 承诺 | 无写审计；导出可记操作者与结算行数 |

**导出行上限**：`SettlementRecordReportConstants.EXPORT_MAX_ROWS`（建议 50000 结算行，与同族报表对齐）；触顶截断并回 `truncated=true`。

**性能硬约束**：§3.3 序号 8～10 必须「集合一次预载」；禁止在 Enrich 循环内调用医保 Extension / 按 payment 查 static。

---

## 7. 测试要点

### 7.1 功能测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| init 校验 reportScope | 应用 | 单测 Support | P0 |
| 一结算一行（收/退/反结） | 应用/领域 | 集成 | P0 |
| 同就诊 ≥2 出小计；=1 无小计 | 应用 | 单测 Subtotal | P0 |
| AMB/IMP 列裁剪 | 应用 Enrich | 单测 | P0 |
| 体检/工伤排除 | 应用+领域 | 集成 | P0 |
| 已交/未交均可查 | 领域 | 集成 | P0 |
| bill_date 窗命中 | 领域 | 集成 | P0 |
| 导出同筛仅结算行+表尾合计（无小计） | 应用 | 集成 | P0 |

### 7.2 非功能测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 月窗分页时延 | 集成 | 手工/压测 | P1 |
| 禁止 N+1（static/医保） | 应用 | 单测/日志断言 | P0 |
| 导出触顶 truncated | 应用 | 单测 | P1 |

### 7.3 查询结果一致性

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 同结算与日结患者分项 fin_type/医保列勾稽 | 集成 | 对照日结：static 净额应对齐；日结折后摊销列本期允许不一致（优惠单列） | P0 |
| 页脚=当前筛选全窗结算行代数和（不含小计重复；与翻页无关） | 应用 | 单测 | P0 |
| 同就诊纯诊查费并入实质结算；全诊查费收退仍多行 | 应用 | 单测 ConsultationMerge | P0 |
| 费用/支付全空结算行不进列表/导出/页脚（零元挂号） | 应用 | 单测 stripBlankSettlements | P0 |
| 医生按参与者回显；门诊主诊 / 住院首页出院主诊 | 应用 | 联调 | P0 |

### 7.4 集成测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| IF-01～03 主路径联调（门+住） | 端到端 | 手工/自动化 | P0 |

### 7.5 测试缺口跟踪

| 项 | 说明 |
| --- | --- |
| — | 应用层/前端 v1.2 已落地；集成用例可执行 |

---

## 8. 变更历史

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| v1.4.8 | 2026-11-11 | 导出去掉就诊小计（门/住同 IF-03；列表 IF-02 仍插小计） |
| v1.4.7 | 2026-11-10 | 科室/费用性质/人员类别多选；费用性质含自费；Request 字段改列表 |
| v1.4.6 | 2026-11-10 | 住院诊断改病案首页出院主诊；门诊仍就诊主诊 |
| v1.4.5 | 2026-11-10 | 费用性质/人员类别分列；省市医保与职工居民筛选（BR-RPT-SSL-018） |
| v1.4.4 | 2026-11-10 | 纯挂号诊查费收退整组不展示（BR-RPT-SSL-017） |
| v1.4.3 | 2026-11-10 | 预交金=`DEPOSIT_OFFSET` 与现金分列；页脚单独合计；取消原交预交金覆盖 |
| v1.4.2 | 2026-11-10 | stripBlankSettlements（BR-RPT-SSL-016）；费用合计扣优惠；页脚与列表同剔空行 |
| v1.4 | 2026-11-10 | footer 改全窗；医生/诊断回显；诊查费归并；ConsultationMergeSupport；医生筛选同锚参与者 |
| v1.3 | 2026-11-06 | 审计回写：static 净额+优惠单列；预缴/大病细项本期限制；Mapper 签名与 footer=本页对齐代码 |
| v1.2 | 2026-11-06 | 应用层/前端/菜单落地；分页 footer 本页合计口径；Gap 仍关闭 |
| v1.1 | 2026-11-06 | 领域 `pageSettlementRecordLedger` 已落地；应用层仍目标态 |
| v1.0 | 2026-11-06 | 首版目标态：init/按就诊组分页/导出；四块列；日结金额同源；§2.3 双锚；白名单含目标 `pageSettlementRecordLedger`；依赖 AS Gap 关闭后成码 |
