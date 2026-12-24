# 医技工作量统计 · 应用服务设计（AS）

> **文档职责**：说明「医技工作量统计」报表页的**接口契约（IF）**、业务语义、涉及聚合与 QueryService、规则（BR）、编排意图；作为 **zxplat-application** 报表包实现的编排权威。
>
> **页面边界**：**门诊/住院单选必选**（**默认门诊**）→ **可选医技工作科室（TECH）** → 日期窗（**前端默认近一个月**）→ **查询**；**未选工作科室先各医技科室卡片，点站钻取该科医技人员**（**BR-RPT-MTW-024**）；已选科室直接人员卡片墙；弹窗内 **两大业务 Tab**（**诊疗执行** / **耗材使用**），各 Tab 内 **汇总 / 明细** 双子 Tab（**默认汇总**）；**只读**；**导出仅当前主 Tab 的明细**。
>
> **成稿编号**：AS-RPT-019 · **版本**：v1.9 · **日期**：2026-12-05

> **金额口径**：对齐 `docs/领域/专题/设计决策/DD-报表中心-进售价口径与开立科室-2026-08.md`。禁 Payment 扫库定售价；金额认 **ChargeItem.total_price**；诊疗无进价。与护士（**AS-RPT-002**）、医生（**AS-RPT-001**）三方互斥：本页仅 **TECH 归属 SR + 医技岗**。

---

## 1. 场景概述

### 1.1 目标与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | IF-RPT-MTW-01 页初始化；IF-RPT-MTW-02/03 **诊疗执行**汇总与明细分页；IF-RPT-MTW-04/05 **耗材使用**汇总与明细分页；IF-RPT-MTW-06 导出当前主 Tab 明细；IF-RPT-MTW-07 **医技人员卡片墙批量**（含未选科室时 **医技科室汇总卡**） |
| **在外** | 护士工作量（**AS-RPT-002**，NS 岗 + EXCLUDE_TECH）；科室医生工作量（**AS-RPT-001**）；收费/退费/日结；医技工作站执行写路径（**AS-MT-EXE-001**，本页只读统计）；数据权限 Gate；按**开立科室**（`requesting_org_id`）筛选 |
| **涉及域** | **Procedure** / **ProcedurePerformer**；**ServiceRequest** / **ActivityDefinition**；**DeviceDispense** / **DeviceRequest** / **DeviceDefinition**；**Encounter**；**Practitioner**；**PractitionerRole**（工作科室 `adm_pr_assign.org_id`）；**Organization**（**仅医技 TECH**） |
| **编排权威** | 本文 **§2、§4**；净执行对冲对齐 **DM-CLN-004 §6.2.6**；SR 可见性轴对齐 **AS-MT-EXE-001**（`ServiceRequest.org_id` ∈ TECH） |
| **数据锚点** | 诊疗：净剩 **`COMPLETED` Procedure**（`request_table = wkf_service_request`）且 **SR.org_id 属 TECH**；耗材：医技人员归属的有效发放行 |

### 1.2 角色与关键动作

| 角色 | 关键动作 |
| --- | --- |
| **医技管理 / 科室主任 / 财务** | 选 **门诊/住院**（必选）→ 可选 **医技工作科室** → 选日期 → **查询** → **未选科室看各医技科卡** → 点站看该科医技人员 → 点人员卡看个人明细 → **导出** |
| **系统** | 按 **`encounterScope`** 限定就诊域；按 **TECH 工作科室**（岗位 `adm_pr_assign.org_id`）收窄该科 **医技岗**；按单人可选再收窄；诊疗按 **ServiceRequest.category_enum** 汇总，且 **仅 ONLY_TECH**；耗材按 **高/低值**汇总 |

### 1.3 术语与口径约定

| 术语 | 口径 |
| --- | --- |
| **门诊/住院（必选）** | 页面 **单选**：**门诊** / **住院**；持久化 **`encounterScope`** = **`OUTPATIENT`** / **`INPATIENT`**；**初始化默认门诊**；映射 `Encounter.class_enum`：**`AMB`** / **`IMP`**；切换时清空已选工作科室 |
| **工作科室（可选）** | 机构分类 **`TECH`**；诊疗事实轴=申请<strong>执行科室</strong> `ServiceRequest.org_id`（ONLY_TECH）；人员下拉岗池=**仅 `ROLE_MEDICAL_TECH`**；**未选** = 先各医技科汇总（**BR-RPT-MTW-024**）；**已选** = `SR.org_id=该科`（**禁止**医技岗执行人 IN 滤次数）；**禁止**用 `ChargeItem.requesting_org_id` 冒充 |
| **各医技科室工作量** | IF-07 未选 `organizationId` 时同趟回 `stationCards[]`：科室须为 **TECH**；**按事实科轴分桶**（诊疗=`ServiceRequest.org_id`、耗材=发放房挂靠科，可父级回落 TECH；无法归属入「其他」）；岗池**剔除平台 admin**（**BR-RPT-MTW-025**）；**处置次数与售价皆零的站不入列**（**BR-RPT-MTW-026**）；**禁止**按人多岗整卡重加（**BR-RPT-MTW-024**） |
| **医技人员（可选）** | **未选** = 当前筛选下全部命中医技；**已选** = 仅统计该人（优先于科室集合） |
| **主 Tab / 子 Tab** | 与护士报表同构：**诊疗执行** / **耗材使用** × **汇总**（默认）/ **明细** |
| **诊疗执行事实** | 仅 **`wkf_service_request`** 锚定的 **Procedure**（主 Tab「诊疗执行」） |
| **药品** | **医技与药品无关**：**禁止**扫 `med_medication_request`；页脚/站卡/人员卡 **无**药品合计（**BR-RPT-MTW-028**） |
| **耗材发放房 TECH 轴** | 发放房挂靠（或父科）须为 TECH（**BR-RPT-MTW-029**；与 ONLY_TECH 同切） |
| **金额对账** | **账单主表 = ChargeItem**（与护士 **BR-RPT-NWL-021** 同 enrich）：父行 **`SETTLED ∪ PENDING_SETTLEMENT`**；跳冲销；优先 **`procedure_id`**，未挂执行经申请 **reqId** 桥接且全局只认一次；耗材仅发放锚；收费主键同趟只计一次 |
| **净执行** | **`status_enum = COMPLETED`** 且未被 `CANCEL.refund_id` 对冲 |
| **执行人归属** | 净 COMPLETED 行的 **ProcedurePerformer** 主执行人；选人时按执行人 id 收窄 |
| **执行时间窗** | 闭区间筛选 **`Procedure.recorded_time`** |
| **TECH-SR 切片** | **`serviceRequestOrgClassMode = ONLY_TECH`**：仅申请<strong>执行科室</strong> `ServiceRequest.org_id` 落在 **TECH** 的计入（**BR-RPT-MTW-027**）。已选工作科室再按 **`org_id ∈` 该科** 收窄——**禁止**用医技岗执行人 IN 冒充。**与执行人是否护士无关**——护士代执行仍计本页 |
| **执行汇总维度** | 按 **`ServiceRequest.category_enum`** 分组（含检验/检查等） |
| **耗材纳入状态 / 归属 / 时间 / 汇总维** | 同护士报表精神：随 **`deviceAutoInventoryDeductSwich`**；高/低值 **`hvcm_flag`**；数量 `COALESCE(dispense_quantity, quantity)` |
| **金额** | 匹配 **ChargeItem** 后 **`total_price` 代数 SUM**（售价）；诊疗进价 null；耗材可有进价；已配置折扣时另展示优惠/实收 |
| **导出** | **仅当前主 Tab** 明细；文件名前缀 **「医技工作量」** |
| **租户** | 仅当前租户；**不**做机构/个人数据权限 Gate |

#### 1.3.1 汇总 Tab 结构

| 主 Tab | 汇总行维度 | 计量列 |
| --- | --- | --- |
| **诊疗执行** | 各 **`category_enum`** 一行 | **次数**；页脚售价（诊疗进价 null） |
| **耗材使用** | **高值** / **低值** | **数量**；页脚售价/进价 |

| 合计层级 | 口径 |
| --- | --- |
| **主 Tab 汇总页脚** | 当前筛选下该主 Tab 全部命中合计；已选科室 = 该科全部医技合计 |
| **明细 Tab** | 页脚 digest 与对应汇总 IF 一致 |

#### 1.3.2 明细 Tab 列（业务语义）

| 主 Tab | 必含列（语义） |
| --- | --- |
| **诊疗执行** | 项目名称；诊疗类目；生成来源；执行人；执行时间；患者/就诊标识；售价 / 进价（诊疗进价 null） |
| **耗材使用** | 耗材名称；规格；高/低值；生成来源；执行人；业务时间；数量；单位；售价 / 进价 |

### 1.4 本期范围与非目标

| 类别 | 内容 |
| --- | --- |
| **本期** | IF-RPT-MTW-01～07；双主 Tab × 双子 Tab；TECH-SR 净 Procedure + 耗材发放；ChargeItem 金额 enrich；先医技科后个人；菜单 Flyway **V17** |
| **非目标** | 护士岗/NS 科室（见 **AS-RPT-002**）；医生开立侧（见 **AS-RPT-001**）；写医技执行（见 **AS-MT-EXE-001**）；按开立科室筛选；**药品任何轨**；跨主 Tab 合并导出 |

### 1.5 领域清单（聚合 + 职责 + DM 路径）

| 聚合（域） | 职责摘要 | DM 路径 |
| --- | --- | --- |
| **Procedure** | 诊疗执行事实、净执行对冲 | `docs/领域/DomainModel/DM-CLN-004-Procedure-执行记录.md` |
| **ServiceRequest** | 请求锚点、`category_enum`、`org_id`（TECH 轴） | `docs/领域/DomainModel/DM-WKF-004-ServiceRequest-服务申请.md` |
| **ActivityDefinition** | 诊疗项目名称 | `docs/领域/DomainModel/DM-WKF-001-ActivityDefinition-诊疗项目定义.md` |
| **DeviceDispense** | 耗材发放事实 | `docs/领域/DomainModel/DM-WKF-007-DeviceDispense-耗材发放.md` |
| **DeviceRequest** | 耗材请求、`generate_source_enum` | `docs/领域/DomainModel/DM-WKF-003-DeviceRequest-耗材请求.md` |
| **DeviceDefinition** | 耗材名称、`hvcm_flag` | `docs/领域/DomainModel/DM-ADM-008-DeviceDefinition-器材定义.md` |
| **Encounter** | `class_enum` 门诊/住院域 | `docs/领域/DomainModel/DM-ADM-002-Encounter-就诊.md` |
| **Practitioner / Organization** | 医技人员与 TECH 科室 | `docs/领域/DomainModel/DM-ADM-005-Practitioner-医务人员.md`；`DM-ADM-004` |

### 1.6 业务规则（BR-*）

| 规则 ID | 描述 | 绑定 IF |
| --- | --- | --- |
| **BR-RPT-MTW-001** | **`encounterScope` 必填**；初始化默认门诊；`dateFrom`/`dateTo` 必填且有序；**`organizationIds`（TECH 工作科室）可选多选**；遗留单选 `organizationId` 仍兼容；**`practitionerId` 可选** | 01～07 |
| **BR-RPT-MTW-001a** | **已选工作科室（可多选）**：诊疗按申请执行科室 **`ServiceRequest.org_id ∈ organizationIds`**（配合 ONLY_TECH）；耗材按发放房挂靠科 IN；**禁止**用医技岗执行人 IN 滤次数；人员下拉仍可按医技岗并集；金额按账单挂接/reqId 认领 | 01～07 |
| **BR-RPT-MTW-002** | **`encounterScope`** 映射 AMB/IMP；**禁止**跨域混查 | 02～06 |
| **BR-RPT-MTW-003** | 诊疗仅 **`request_table = wkf_service_request`**；排除 `med_medication_request`；配合 **BR-RPT-MTW-027** | 02、03、06、07 |
| **BR-RPT-MTW-004** | 净执行：`COMPLETED` 且未被 CANCEL 对冲；排除 `STOPPED` | 02、03、06 |
| **BR-RPT-MTW-005** | 时间窗：`recorded_time` 闭区间 | 02、03、06 |
| **BR-RPT-MTW-006** | 选人时按 ProcedurePerformer 主执行人收窄 | 02、03、06 |
| **BR-RPT-MTW-007** | 诊疗汇总：`GROUP BY category_enum` | 02 |
| **BR-RPT-MTW-008** | 诊疗明细回显 GenerateSource（来自 SR） | 03、06 |
| **BR-RPT-MTW-009** | 诊疗明细排序：`recorded_time DESC` | 03、06 |
| **BR-RPT-MTW-010～015** | 耗材状态/归属/时间/hvcm/数量/GenerateSource：与护士报表同开关口径，执行人收窄为医技岗 | 04、05、06 |
| **BR-RPT-MTW-016** | 未选科室未选人 = 该域全院医技合计；已选科室 = 该科医技合计；已选人 = 单人 | 02、04 |
| **BR-RPT-MTW-017～019** | 查询默认诊疗·汇总；汇总与明细筛选 payload 一致；导出仅当前主 Tab 明细 | 前端；02～06 |
| **BR-RPT-MTW-021～023** | ChargeItem 金额 enrich、页脚合计、折扣列展示口径对齐护士/DD | 01～07 |
| **BR-RPT-MTW-024** | 各医技科室站卡：未选科室回 `stationCards[]`（仅 TECH）；**事实科轴分桶**（SR.org / 发放房挂靠科 → TECH，含父级回落；未归属→「其他」）；站卡加总须勾回页脚；**禁止**按人多岗整卡计入多站；总览事实扫描按 ONLY_TECH（**禁止**再套医技岗执行人 IN）；人员下拉仍可按医技岗 | 07 |
| **BR-RPT-MTW-025** | 岗池剔除平台 admin / ROLE_ADMIN | 01、07 |
| **BR-RPT-MTW-026** | 零工作量站卡不入列 | 07 |
| **BR-RPT-MTW-027** | **ONLY_TECH**：`prepareMedicalTechWorkloadQueryScopesSafely` 须在 Loader 默认 EXCLUDE_TECH **之前**写入 `ONLY_TECH`；落点 `NurseWorkloadProcedureReportCriteriaSupport#buildServiceRequestOrgClassPredicate` | 02～07 |
| **BR-RPT-MTW-028** | **医技禁止药品轨**：IF-07 **不得**调用 `listNurseMedicationWorkloadDetail`；`totalMedicationSaleAmount` / `medicationSaleTotal` 固定 0 或不展示 | 07 |
| **BR-RPT-MTW-029** | **耗材发放房仅 TECH**：发放房挂靠科（或父科）class=TECH 计入医技、排除护士；**归属轴是发放房挂靠科，禁止再套医技岗执行人集合**（护士在 TECH 房扣库仍归医技）；已选工作科室按发放房挂靠本级/父级收窄 | 04～07、卡片墙 |

---

## 2. 页面与接口总览（契约概览）

| IF 编号 | 用户动作 | 接口语义 | 读/写 | 关键规则 | 涉及领域 | 查询服务 |
| --- | --- | --- | --- | --- | --- | --- |
| IF-RPT-MTW-01 | 进入报表页 | 门诊/住院单选、TECH 工作科室下拉、医技人员下拉、默认日期 | 读 | BR-RPT-MTW-001、001a、002 | Practitioner / Organization | `PractitionerRoleScopeLoader`；`OrganizationQueryService#listOrganizationsForMedicalTech` |
| IF-RPT-MTW-02 | 诊疗·汇总查询 | 按 category_enum 汇总次数 + 页脚金额 | 读 | BR-RPT-MTW-001～007、016、021～022、027 | Procedure / ServiceRequest / ChargeItem | `ProcedureQueryService#summarizeNurseExecutionWorkloadByCategory`（Query 预置 ONLY_TECH） |
| IF-RPT-MTW-03 | 诊疗·明细 / 翻页 | 净执行分页明细 + GenerateSource + 金额 | 读 | BR-RPT-MTW-001～009、021、027 | Procedure / SR / ActivityDefinition | `ProcedureQueryService#pageNurseExecutionWorkloadDetail` |
| IF-RPT-MTW-04 | 耗材·汇总 | 按高/低值汇总数量 + 页脚金额 | 读 | BR-RPT-MTW-001～002、010～016、022 | DeviceDispense / DeviceDefinition | `DeviceDispenseQueryService#summarizeNurseConsumableWorkloadByHvcm` |
| IF-RPT-MTW-05 | 耗材·明细 / 翻页 | 发放行分页 + 金额 | 读 | BR-RPT-MTW-001～002、010～015、021 | DeviceDispense / DeviceRequest | `DeviceDispenseQueryService#pageNurseConsumableWorkloadDetail` |
| IF-RPT-MTW-06 | 导出 | 当前主 Tab 明细 Excel | 读 | BR-RPT-MTW-019 | 同 IF-03 或 IF-05 | 同对应明细 IF |
| IF-RPT-MTW-07 | 卡片墙 | 按人分桶；未选科室回事实科轴 `stationCards[]` | 读 | BR-RPT-MTW-024～028、027 | 同 IF-03+05；Organization | `listNurseExecutionWorkloadDetail` / `listNurseConsumableWorkloadDetail`（**禁止**药品轨） |

> **HTTP**：一律 `POST /api/app/medicalTechWorkloadReport/{methodName}`（`AppServiceControllerRegistrar`）。  
> **交互**：点「查询」并行当前主 Tab 汇总+明细；导出绑定当前主 Tab。

---

## 3. 缺口跟踪（Gap）

**无待跟踪缺口**（2026-11-24：`MedicalTechWorkloadReportAppService` 已落地；领域读侧复用 **DM-CLN-004** / **DM-WKF-007** 护士工作量 Query API，Query 预置 **ONLY_TECH**）。

> **不算 Gap**：应用层复用 `NurseWorkloadLoader` / Assembler / AmountEnricher / Mapper 与护士 Response DTO——属实现复用，契约以本文 IF/BR 为准。

---

## 4. 接口编排说明书（业务步骤）

### IF-RPT-MTW-01 页面初始化

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 用户进入医技工作量统计页 |
| **主路径步骤** | 下发门诊/住院单选（默认门诊）→ TECH 工作科室下拉 → 医技人员下拉（可随科室收窄）→ 默认日期 → 默认诊疗·汇总；`discountFeatureEnabled` |
| **关键分支** | 切换门诊/住院 → 清空已选科室/人员 |
| **失败分支** | 主数据不可用 → EX-RPT-MTW-101 |

### IF-RPT-MTW-02 诊疗执行汇总查询

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 已选 encounterScope、有效日期窗 |
| **主路径步骤** | Gate 筛选项 → Mapper 建 Query → 工作科室收窄医技岗 → **写入 ONLY_TECH 后** prepare scope → 按 category 汇总净 COMPLETED → 术语展示 → 页脚金额 enrich |
| **关键分支** | 无命中：空表 + 合计 0 |
| **失败分支** | 筛选项非法 → EX-RPT-MTW-102；查询失败 → EX-RPT-MTW-104 |

### IF-RPT-MTW-03 诊疗执行明细分页

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | 同 IF-02 Gate/ONLY_TECH → 明细分页 → 批量 SR/Activity/人患就诊 enrich → GenerateSource → 金额 enrich |
| **查询侧说明** | 翻页不触发 IF-02 |

### IF-RPT-MTW-04 / IF-RPT-MTW-05 耗材汇总与明细

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | Gate → 医技岗收窄 → prepare（耗材 hvcm）→ 按开关读发放态 → hvcm 汇总或明细分页 → 金额 enrich |
| **失败分支** | 同 IF-02 |

### IF-RPT-MTW-06 导出明细 Excel

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | 识别当前主 Tab → 与 IF-03/05 同 Gate 与 ONLY_TECH → 循环分页至上限 → Excel（文件名前缀「医技工作量」） |
| **失败分支** | 无明细 → EX-RPT-MTW-201；超限/失败 → EX-RPT-MTW-105 |

### IF-RPT-MTW-07 医技人员卡片墙批量

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | Gate → ONLY_TECH prepare → 一次装诊疗+耗材事实 → 金额 enrich → 按人分桶；未选科室装配 TECH `stationCards[]` 且 `cards=[]`；已选科室回 `cards[]` |
| **查询侧说明** | 禁止前端翻页明细再分桶；禁止按站 N+1 查岗 |

---

## 5. 业务异常与用户提示

| 异常 ID | 场景 | 用户提示 | 可重试 |
| --- | --- | --- | --- |
| EX-RPT-MTW-101 | 初始化失败 | 页面配置加载失败，请稍后重试 | 是 |
| EX-RPT-MTW-102 | 未选门诊/住院或日期非法 | 请选择门诊或住院及有效的查询日期 | 是 |
| EX-RPT-MTW-104 | 汇总或明细查询失败 | 查询失败，请稍后重试 | 是 |
| EX-RPT-MTW-105 | 导出失败或超上限 | 导出失败，请缩小日期范围后重试 | 是 |
| EX-RPT-MTW-201 | 导出无明细 | 当前条件下无明细可导出 | 是 |

> 错误码常量：`ErrorCodeConstants.RPT_MTW_101`～`201`。

---

## 6. 事件语义与消费方

| 事件 | 来源 | 对本页的影响 |
| --- | --- | --- |
| `ProcedureRecordCompletedEvent` / Cancel 对冲 | **AS-MT-EXE-001** / 护士站执行（TECH-SR 代执行） | 手动查询后反映净执行 |
| 耗材发放完成/回退 | 医技/护士耗材路径 | 手动查询后反映耗材统计 |

> 本页 **不发布**领域事件；**手动查询**为准。

---

## 7. 非功能性需求

| 维度 | 要求 |
| --- | --- |
| **性能** | 与护士报表同级：Encounter.class EXISTS；禁止月窗巨型 encounter IN；SR 类目按事实 requestId enrich；金额按锚点分块 IN；站卡岗位一次批量；禁止为页脚二次全量展示 enrich |
| **一致性** | 只读快照；与护士页对同一 ChargeItem 售价同价 |
| **权限** | 租户隔离；无额外 Gate |
| **导出** | AnnotatedExcelExporter；仅当前主 Tab；上限同护士导出常量 |

---

## 8. 测试要点（业务视角）

| 类别 | 要点 |
| --- | --- |
| **门诊/住院** | 必选；默认门诊；切换清空科室 |
| **医技科总览** | 未选科室回 TECH stationCards；点站钻取；已选科室不回站卡 |
| **岗池 / 执行科** | 人员下拉仅 ROLE_MEDICAL_TECH；诊疗次数按 SR 执行科室 ONLY_TECH（含护士代执行） |
| **ONLY_TECH** | TECH-SR 在医技页可见；同条件护士页不可见 |
| **护士代执行** | 护士执行 TECH 归属项目 → 计医技、不计护士 |
| **净执行 / 金额 / 导出** | 对冲、ChargeItem 售价、仅当前主 Tab |

---

## 9. 关联文档与变更历史

| 类型 | 路径 |
| --- | --- |
| **Procedure** | `docs/领域/DomainModel/DM-CLN-004-Procedure-执行记录.md` |
| **ServiceRequest** | `docs/领域/DomainModel/DM-WKF-004-ServiceRequest-服务申请.md` |
| **DeviceDispense** | `docs/领域/DomainModel/DM-WKF-007-DeviceDispense-耗材发放.md` |
| **医技执行写路径** | `docs/应用/zxplat-application/AppService/AS-MT-EXE-001-医技工作站医技执行.md` |
| **并列护士** | `docs/应用/zxplat-application/AppService/AS-RPT-002-护士工作量统计.md` |
| **并列医生** | `docs/应用/zxplat-application/AppService/AS-RPT-001-科室医生工作量统计.md` |
| **详细设计编号** | AS-RPT-019-SDD（`docs/应用/zxplat-application/AppService-SDD/AS-RPT-019-医技工作量统计-SDD.md`） |
| **DD** | `docs/领域/专题/设计决策/DD-报表中心-进售价口径与开立科室-2026-08.md` |

| 版本 | 日期 | 变更摘要 |
| --- | --- | --- |
| v1.9 | 2026-11-30 | **代码先行回写**：TECH 工作科室支持 **`organizationIds` 多选**（遗留单选兼容）；执行科/发放房挂靠 IN；**BR-RPT-MTW-001/001a** |
| v1.9 | 2026-12-05 | **代码先行回写**：导出翻页 `copyQueryWithPaging` **必须**抄 `deviceDispenseLocationOrganizationIds`（耗材选科挂靠科），禁止与页面明细口径分裂 |
| v1.8 | 2026-11-24 | **代码先行回写**：总览/选科按申请**执行科室** `SR.org_id` 收窄，废止医技岗执行人滤次数；金额认待结+已结 |
| v1.7 | 2026-11-24 | **代码先行回写**：未挂 `procedure_id` 经申请 reqId 桥接且全局只认一次（同护士 **BR-RPT-NWL-021** v1.26） |
| v1.6 | 2026-11-24 | **代码先行回写**：金额对齐 AS-RPT-001/005（`SETTLED` 父行、跳冲销、分块去重、耗材仅发放锚） |
| v1.5 | 2026-11-24 | **代码先行回写**：金额对账改为 **ChargeItem 主表 + 仅 `procedure_id`**；废止 SR.`service_id` 回落 |
| v1.4 | 2026-11-24 | **代码先行回写**：**BR-RPT-MTW-029** 耗材按发放房挂靠科归属，禁止医技岗执行人过滤把护士扣库滤成 0 |
| v1.3 | 2026-11-24 | **代码先行回写**：**BR-RPT-MTW-024** 站卡改事实科轴（禁多岗整卡重加）；**BR-RPT-MTW-028** 改为医技禁止药品轨；金额曾写优先 `procedure_id`（**v1.5 废止 SR 回落**） |
| v1.2 | 2026-11-24 | **代码先行回写**：**BR-RPT-MTW-028** 曾写药品售价独立块（**v1.3 废止**）；**BR-RPT-MTW-029** 耗材发放房仅 TECH |
| v1.1 | 2026-11-24 | **独立成稿**：按 AS 九章骨架重写；不再以「护士母版差异表」代替契约 |
| v1.0 | 2026-11-24 | 首版薄壳（代码先行）；IF-RPT-MTW-01～07 |
