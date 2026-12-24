# 住院手术工作站 · 应用服务设计（AS）

> **文档职责**：巡回护士**手术工作站**契约——手麻科室患者队列、**手术本体**校对/执行、手术域划价补费、手术费用统计；与护士站职能分轨。
>
> **编码**：AS-IP-SUR-WS-001 · **版本**：v2.9 · **日期**：2026-11-05

---

## 1. 场景概述

### 1.1 目标与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | IF-IP-SUR-WS-00～08、**09**（见 §2；08 为前端打印编排；**09** 取消执行+退回草稿） |
| **在外** | 医生手术/术前嘱托开立（**AS-IP-DOR-012** / **AS-IP-DOR-003**）；**麻醉**全链路（**AS-IP-ANES-WS-001**）；普通护士站校执（**AS-IP-NUR-003/004**，含**术前嘱托**）；左侧患者树若共用 **AS-IP-NUR-001** 可见性则仅作参考，本站队列以**手麻科室**为轴 |
| **涉及域** | Encounter；ServiceRequest（术式 24 / 手术嘱托 52+SURGERY）；Procedure；ChargeItem；MedicationRequest（只读，本站不校执药嘱）；InpatientOrderLookupLoader |
| **编排权威** | 以本文 **§2、§4** 为准；口径 **`docs/领域/专题/需求/住院手术-已定业务口径.md` v0.35** |

### 1.2 角色与关键动作

| 角色 | 关键动作 |
| --- | --- |
| **巡回护士** | 选手麻科室 → 查患者队列 → 进入某患者 → 查**手术本体**医嘱 → **校对** / **执行** / **取消执行（含退回草稿）** → 行内**预览并打印**该手术医嘱单 → **手术划价**（挂主术式父项补费）→ 查看**费用清单**（手术明细 + 住院总费用）→ **完整预结算**试算（不落账） |
| **系统** | 队列按手麻科室与手术存在门槛过滤；校对/执行写路径置 `surgeryWorkstationVerify`/`surgeryWorkstationExecute` 旁路后委派护士站写核；**取消执行**委派取消写核后再委派校对退回；划价/统计委派 `NurseStationInpatientBillingAppService` / 费用明细读核并带**手术域**范围 |

### 1.3 术语与口径约定

| 术语 | 口径 |
| --- | --- |
| **手术本体** | 类目 **24**（挂靠 `procedure_definition_id` 术式）或 **52 + `entrust_type_enum=SURGERY`** 手术嘱托；**不含** 52+basedOn 术前嘱托 |
| **手麻科室** | 人员维护 `StaffScope=SURGERY_ANESTH_ORG`；左侧勾选类比护士站病区；未配置 → 空页不抛 |
| **队列门槛** | 默认 `SIGNED_SURGERY`（含待巡回校对）；`includeAllPatients=true` 时不按手术门槛收窄 |
| **签发/校对后可见性** | 医生**签发**后，普通护士站医嘱执行列表对手术本体**只读**（禁校禁执）；麻醉站仍须本站**校对后**只读。医生撤/删手术须先本站**取消执行**（本站取消=取消执行+退回草稿；及麻醉站先撤麻，见 **BR-IP-SUR-REVOKE-001**） |
| **一键校执对称** | 正向常「自动校对 + 执行」；逆向本站**取消执行**须同事务 **CANCEL 对冲 + ACTIVE/VERIFIED→DRAFT**（**BR-IP-SUR-WS-011**），禁止只对冲留 VERIFIED |
| **手术划价** | 复用 **AS-IP-NUR-005 · IF-IP-PRC-04** 语义，父项仅**主术式**；Charge **`surgery-pricing`**（**BR-IP-PRC-037**）；前置 **BR-IP-PRC-036**；耗材选品取药模板键=**登录手术室**（手术室为住院分类、在取药科室自配候选耗材房；**BR-IP-PRC-017** 手术例外），**不**跟患者住院科室、**不开药**；与护士划价/麻醉划价互不影响 |
| **手术统计** | 复用 **AS-IP-NUR-006 · IF-IP-CDT-02**，入参等价 `surgeryStatisticsOnly=true`；**仅** `surgery-execute`/`surgery-pricing`；**排除** `nurse-pricing`/`anesthesia-*`（**BR-IP-CDT-022** / **BR-IP-SUR-WS-007**）；响应另回 `encounterTotals`（住院总费用，未做手术域过滤） |
| **完整预结算** | 费用清单 Tab 开放临床「完整预结算」；试算口径为**整次住院待结算**（**AS-IP-STL** / `InpatientSettleAppService#preSettleInpatientCharges`），**不是**仅手术明细；明细表仍只展示手术域行 |

### 1.4 本期范围与非目标

| 类别 | 内容 |
| --- | --- |
| **本期（已落地）** | IF-IP-SUR-WS-00～03（队列 + 校执写）；**IF-09** 取消执行+退回草稿；**IF-08** 行内预览打印（前端） |
| **目标态（待前端/App 挂接）** | IF-IP-SUR-WS-04～07（手术列表读 + 划价 + 统计委派） |
| **非目标** | 麻醉申请/执行；术前嘱托校执（仍在 **AS-IP-NUR-003/004**）；医生手术申请页 CRUD（**AS-IP-DOR-012**）；护士站手麻专用 Tab |

### 1.5 领域清单（聚合 + 职责 + DM 路径）

| 聚合（域） | 职责摘要 | DM 路径 |
| --- | --- | --- |
| **ServiceRequest** | 术式/手术嘱托；校执状态 | `DM-WKF-004` |
| **Procedure** | 手术执行事实；划价 Procedure | `DM-CLN-004` |
| **ChargeItem** | 手术划价/执行费用 | `DM-ADM-011` |
| **Encounter** | 在院上下文、手麻科室轴 | `DM-ADM-002` |
| **InpatientOrderLookupLoader** | 手术本体列表骨架 | DM §6.2 住院医嘱查询 |

### 1.6 业务规则（BR-*）

| 规则 ID | 描述 | 绑定 IF |
| --- | --- | --- |
| **BR-IP-SUR-WS-001** | 须绑定当前 **Practitioner**；未绑定 → 拒绝打开本站 | 00～07 |
| **BR-IP-SUR-WS-002** | 手麻科室 Option / 队列：未配手麻科室 → **空列表/空页**，不抛业务异常（提示人员维护） | 00、01 |
| **BR-IP-SUR-WS-003** | **仅手术本体**可 IF-02/03 校执；术前嘱托、麻醉、普通医嘱 → 拒绝（**EX-IP-SUR-WS-201**） | 02、03 |
| **BR-IP-SUR-WS-004** | 校对/执行委派 **AS-IP-NUR-003/004** 写核，且请求置 `surgeryWorkstationVerify` / `surgeryWorkstationExecute=true`；规则与护士站一致（含成组/中药扩行等） | 02、03 |
| **BR-IP-SUR-WS-005** | 手术列表读侧：`surgeryApplyOnly` 等价范围（仅手术本体）；**禁止**护士站 specialty 开关语义 | 04 |
| **BR-IP-SUR-WS-006** | 手术划价：父项须主术式且 **BR-IP-PRC-036**；Charge **BR-IP-PRC-037**；耗材选品取药模板键=登录手术室（**BR-IP-PRC-017** 手术例外；不开药） | 05、06 |
| **BR-IP-SUR-WS-007** | 手术统计：与 **BR-IP-CDT-022** 手术侧同口径——`surgery-pricing` 进、`nurse-pricing`/`anesthesia-pricing` 不进；实现 `NurseStationCostDetailSurgeryStatisticsSupport` | 07 |
| **BR-IP-SUR-WS-008** | 患者队列状态：默认**在科**（`IN_PROGRESS`/`ON_HOLD`/`PENDING`/`COMPLETED`），**不含**待入科 `REGISTERED`；`stayScope=NOT_IN_HOSPITAL` 仅 `DISCHARGED`（类预交金查离院，无流水 EXISTS）；与手术门槛正交 | 01 |
| **BR-IP-SUR-WS-009** | 费用清单：行/`totals` 仍手术域；并列展示 `encounterTotals`（住院总费用）；「完整预结算」试算**整次住院**待结算费用，UI 须提示与手术明细口径差异；正式结算仍在收费处 | 07 |
| **BR-IP-SUR-WS-010** | 手术执行行内打印：**仅**当前行对应手术申请（术式 24 + 挂靠术前嘱托）；**禁止**打出本就诊全部临嘱 / 麻醉 AA；先**预览**确认后再送打（场景 `ip-tempOrder-print`） | 08 |
| **BR-IP-SUR-WS-011** | 本站**取消执行**=取消执行（**AS-IP-NUR-012**）+ 校对退回草稿（**AS-IP-NUR-003 IF-IP-AUD-03**）；手麻科室旁路；仅手术本体退回；对称一键校对并执行，解锁 **BR-IP-SUR-REVOKE-001** | 09 |

---

## 2. 页面与接口总览（契约概览）

| IF 编号 | 用户动作 | 接口语义 | 读/写 | 关键规则 | 状态变化 | 涉及领域 | 查询服务 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| IF-IP-SUR-WS-00 | 打开工作站 / 刷新科室 | 列出当前人员手麻科室 Option | 读 | BR-IP-SUR-WS-001、002 | 无 | Encounter / Org | 人员岗位读侧 |
| IF-IP-SUR-WS-01 | 勾选科室、切换在院/离院与「全部患者」、分页 | 手麻科室轴**患者队列** | 读 | BR-IP-SUR-WS-001、002、008 | 无 | Encounter | `EncounterQueryService` 等 |
| IF-IP-SUR-WS-02 | 勾选 → **校对通过** | 巡回校对手术本体（`verifySurgeryOrders`） | 写 | BR-IP-SUR-WS-003、004 | `ACTIVE→VERIFIED` 等 | Med/Service | — |
| IF-IP-SUR-WS-03 | 勾选槽位 → **执行** | 巡回执行手术本体（`executeSurgeryOrders`） | 写 | BR-IP-SUR-WS-003、004 | 写 Procedure；Charge `surgery-execute` | Procedure + Charge | — |
| IF-IP-SUR-WS-09 | 已执行行 → **取消执行** | 取消执行 + 退回草稿（`cancelExecuteSurgeryOrders`） | 写 | BR-IP-SUR-WS-011；委派 CXL/AUD | CANCEL 对冲；SR→DRAFT | Procedure + ServiceRequest + Charge/Dispense | — |
| IF-IP-SUR-WS-04 | 选中患者 → 切换校对/执行 Tab → 查询 | **手术本体**医嘱列表（校执用） | 读 | BR-IP-SUR-WS-005 | 无 | InpatientOrderLookupLoader + Med/Service | 同护士站列表 Query |
| IF-IP-SUR-WS-05 | 打开手术划价 → 查询父项 | 可补费**主术式**父医嘱列表 | 读 | BR-IP-PRC-036；**BR-IP-SUR-WS-006** | 无 | ServiceRequest + Procedure | 同 **IF-IP-PRC-03** |
| IF-IP-SUR-WS-06 | 选中父项 → 补费确认 | **手术划价**补费写 | 写 | BR-IP-PRC-004～013、036、037 | 同 IF-IP-PRC-04 手麻父项 | Service + Procedure + Charge | — |
| IF-IP-SUR-WS-07 | 选日期 → 查询统计；可点完整预结算 | **手术费用**明细/汇总 + **住院总费用**；预结算试算 | 读（预结算不落账） | BR-IP-CDT-022；**BR-IP-SUR-WS-007、009** | 无 | ChargeItem + Procedure；结算试算 | `ChargeItemQueryService` 等；`InpatientSettleAppService` |
| IF-IP-SUR-WS-08 | 手术执行行内「打印」 | **预览并打印**该手术申请临时医嘱单（前端编排，无独立后端写接口） | 读（打印） | **BR-IP-SUR-WS-010** | 无 | ServiceRequest（医生站已开立 + 已校对合并） | 医生站医嘱列表 + 护士校对列表；模板 **AS-BAS-PRT-001** |

---

## 3. 缺口跟踪（Gap）

**无待跟踪缺口**（校执/划价/统计编排均复用已落地护士站与 DM 能力；工作站 App 层挂接 IF-02/05～07 不属于 Gap）。

---

## 4. 接口编排说明书（业务步骤）

### IF-IP-SUR-WS-00 手麻科室 Option

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 用户已登录且绑定 Practitioner |
| 主路径 | 解析人员手麻科室配置 → 输出 Option 列表（含拼音/五笔） |
| 关键分支 | 未配置手麻科室 → 空列表 |
| 失败分支 | 未绑定医务人员 → 业务异常 |
| 查询侧 | 只读岗位块，不写库 |

### IF-IP-SUR-WS-01 患者队列

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 同 00 |
| 主路径 | 清洗勾选 `organizationIds` → 按 `stayScope` 解析在科/离院状态并集 → 按手麻科室分页 → 默认仅含**手术本体**门槛 → 组装患者卡片 |
| 关键分支 | 默认 `stayScope=IN_HOSPITAL`（护士站「在科」四态，**不含**待入科）；`NOT_IN_HOSPITAL`→仅已离院；`includeAllPatients=true` → 不按手术门槛过滤；未配科室 → 空页 |
| 失败分支 | 未绑定医务人员 → 业务异常 |
| 查询侧 | `SurgeryAnesthWorkstationPatientQueueSupport` + `SurgeryAnesthWorkstationPatientQueueAssembler`；`statusEnumIn` 经通用 `pageInpatientEncounterContexts` **真正下推** |
| 卡片字段 | 与护士站队列主信息对齐（**不含**待校/待执计数）：身份/状态/住院号、**费用性质·险种**、**诊断摘要**（加载 `diagnosisJson`）、**余额**（现金户 − 待结算，同 IF-IP-NUR-02）、**病区\|病房\|床**、主治/责护；另回填默认挂账 `accountId` |

### IF-IP-SUR-WS-02 校对手术本体

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 请求非空；勾选均为手术本体 |
| 主路径 | 置 `surgeryWorkstationVerify=true` → 委派 **verifyNurseStationOrders** |
| 关键分支 | 停嘱校对/成组扩行等同 **AS-IP-NUR-003** |
| 失败分支 | 非手术本体 / 护士站 Gate 失败 → 整批失败 |
| 查询侧 | 写前 Pre 同 IF-IP-AUD-02 |

### IF-IP-SUR-WS-03 执行手术本体

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 已校对；槽位合法 |
| 主路径 | 置 `surgeryWorkstationExecute=true` → 委派 **executeNurseStationOrders** |
| 关键分支 | 术式行不计费；Charge 分码 `surgery-execute` |
| 失败分支 | 非手术本体 → **EX-IP-SUR-WS-201** |
| 查询侧 | 写路径同 **IF-IP-EXE-02** |

### IF-IP-SUR-WS-09 取消执行手术本体（含退回草稿）

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 已执行净剩 COMPLETED 槽位；手麻科室可见 |
| 主路径 | 置 `surgeryAnesthWorkstationScope=true` → 委派 **cancelNurseStationOrderExecutions** → 由 procedure 反查手术本体 SR → 委派 **rejectNurseStationOrders**（ACTIVE/VERIFIED→DRAFT） |
| 关键分支 | 无待退回态 SR（已草稿）→ 仅取消对冲成功；非手术本体 procedure 不退回 |
| 失败分支 | 取消/退回门控失败整批回滚（同事务） |
| 查询侧 | 写前同 **AS-IP-NUR-012** / **AS-IP-NUR-003** |

### IF-IP-SUR-WS-04 手术本体医嘱列表

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 已选队列中患者；Encounter 在手麻科室轴可见 |
| 主路径 | 调用与 **IF-IP-AUD-01 / IF-IP-EXE-01** 同构列表装载，强制 `surgeryApplyOnly=true` 且**仅手术本体**（排除纯术前嘱托若需独立 Tab 则另参 **AS-IP-NUR-003**） |
| 关键分支 | 校对 Tab / 执行 Tab 状态过滤与护士站一致 |
| 失败分支 | Encounter 不可见 → 拒绝 |
| 查询侧 | InpatientOrderLookupLoader + OrderView 组装 |

### IF-IP-SUR-WS-05 手术划价父项列表

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 选中单患者或多患者 |
| 主路径 | 委派 **listSupplementParentOrders**，过滤仅**主术式**且已执行（**BR-IP-PRC-036**） |
| 关键分支 | 无已执行术式 → 空列表 |
| 失败分支 | 可见性 Gate 失败 |
| 查询侧 | 同 **IF-IP-PRC-03** |

### IF-IP-SUR-WS-06 确认手术划价

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 父锚点为主术式；未与直接划价混批 |
| 主路径 | 委派 **confirmSupplementNurseStationPricing**；Charge **`surgery-pricing`** |
| 关键分支 | 同 **BR-IP-PRC-037** |
| 失败分支 | **EX-IP-PRC-302** 等 |
| 查询侧 | 写路径同 **IF-IP-PRC-04** |

### IF-IP-SUR-WS-07 手术费用统计（费用清单）

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 单 `encounterId`；日期区间合法 |
| 主路径 | 委派费用明细读核，`surgeryStatisticsOnly=true` → 行与 `totals` 为手术域；响应含 `encounterTotals`（住院合计，**BR-IP-SUR-WS-009**） |
| 关键分支 | 明细/汇总模式与 **AS-IP-NUR-006** 一致；工具条「完整预结算」→ 临床预结算编排（3101→2301→2303 试算，**不落账**；收费行取**整次住院**待结算，非仅手术域） |
| 失败分支 | 缺 product/category → 整单失败（**BR-IP-CDT-009**）；预结算失败按结算/医保提示 |
| 查询侧 | `InpatientNurseStationCostDetailLoader`；预结算 `InpatientSettleAppService#preSettleInpatientCharges` |

### IF-IP-SUR-WS-08 手术医嘱单预览打印（前端）

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 手术执行列表已有行；行上具备申请单号或术式 `requestId` |
| 主路径 | 前端 `printSurgeryTempOrder`：取数与执行页同口径 `listNurseStationOrderExecute`（`surgeryApplyOnly` + `surgeryWorkstationList`）+ **按行** `prescriptionNo`/`requestId` 收窄 → `preview=true` → 确认后送打（`ip-tempOrder-print`） |
| 关键分支 | 无手术可打行 → 提示「没有可打印的手术医嘱」；用户关闭预览不送打 |
| 失败分支 | 缺就诊或申请标识 → 前端警告，不调打印 |
| 查询侧 | **同 IF-IP-EXE-01 手术站列表**；禁止再拉医生站全量临嘱后前端猜类目；**无**专用打印写接口 |
| 院点注意 | 国基 `build-print-source` override 须支持 `orderPrintDataSource=surgery_workstation` |

---

## 5. 业务异常与用户提示

| 场景 | 用户提示语义 | 可重试 |
| --- | --- | --- |
| 未绑定医务人员 | 无法打开手术工作站 | 配置后重试 |
| 非手术本体校执 | 仅允许巡回护士处理手术本体 | 否 |
| 父术式未执行即划价 | 须先执行主术式后再划价（**EX-IP-PRC-302**） | 否 |
| 请求为空 | 校对/执行请求不能为空 | 是 |
| 行内打印缺申请标识 | 当前手术缺少申请标识，无法打印 | 否 |
| 无可打手术医嘱 | 没有可打印的手术医嘱 | 是 |

---

## 6. 事件语义与消费方

| 事件 | 触发点 | 消费方 | 幂等 |
| --- | --- | --- | --- |
| 药/诊校对、执行、划价领域事件 | IF-02/03/06 Cmd 落库后 | InpatientOrderListSkeleton 投影；费用明细读侧 | 由域层保证 |

---

## 7. 非功能性需求

| 项 | 承诺 |
| --- | --- |
| 批量上限 | 校执写路径同护士站 ≤50 扩行前勾选 |
| 事务 | 校执/划价写接口整批同一事务 |
| 审计 | 校对人/执行人/划价人取当前 Practitioner |
| 权限 | 菜单 **ROLE_CIRCULATING_NURSE** + 平台管理员 |

---

## 8. 测试要点（业务视角）

| 要点 | 说明 |
| --- | --- |
| 队列 | 无手麻科室空页；默认仅有手术；全部患者开关 |
| 分轨 | 普通护士站不能校执手术本体；本站可以 |
| 划价 | 未执行术式不可补费；Charge 展示「手术划价」 |
| 统计 | 本站手术划价进手术统计；护士划价、麻醉划价均不进；费用清单并列住院总合计 |
| 预结算 | 完整预结算金额对齐住院总待结算；手术明细行不变 |
| 只读 | 签发后普通护士站医嘱执行列表可见手术本体只读；麻醉站仍校对后可见 |
| 行内打印 | 仅当前手术申请进纸面；本就诊其它临嘱不出现；先预览再送打 |

---

## 9. 关联文档与变更历史

| 文档 | 关系 |
| --- | --- |
| `docs/领域/专题/需求/住院手术-已定业务口径.md` | v0.36+ 产品口径（含签发后护士站只读、手麻取房三轨、**BR-IP-SUR-REVOKE-001**） |
| **AS-IP-NUR-003/004/005/006** | 委派写核与划价/统计 |
| **AS-IP-SUR-WS-001-SDD** | 实现详细设计 |

### 9.2 变更历史

| 版本 | 日期 | 变更摘要 |
| --- | --- | --- |
| v2.10 | 2026-11-11 | **代码先行回写**：**BR-IP-SUR-WS-006** / **BR-IP-PRC-017**：手术划价耗材取药模板键=登录手术室（不开药）；与护士/麻醉互不影响；对齐 **AS-IP-NUR-005 v2.37** |
| v2.9 | 2026-11-05 | **代码先行回写**：普通护士站医嘱执行列表对手术本体改为**签发后只读**（麻醉站仍校对后）；对齐 **`住院手术-已定业务口径` v0.35** / **AS-IP-NUR-004 v2.78** |
| v2.8 | 2026-10-31 | **代码先行回写**：新增 **IF-IP-SUR-WS-09** / **BR-IP-SUR-WS-011**——取消执行=取消对冲+退回草稿（对称一键校对并执行）；前端改调 `cancelExecuteSurgeryOrders` |
| v2.7 | 2026-10-30 | **代码先行回写**：新增 **IF-IP-SUR-WS-08** / **BR-IP-SUR-WS-010**——手术执行行内仅打该手术申请，先预览再送打；国基 override 须对齐 `applyScope`+`rowScope` |
| v2.6 | 2026-10-30 | **代码先行回写**：**BR-IP-SUR-WS-009**：费用清单保留手术明细；回填 `encounterTotals`；开放完整预结算（整次住院试算） |
| v2.5 | 2026-10-29 | **代码先行回写**：**BR-IP-SUR-WS-008**：IF-01 默认在科（排除待入科），`stayScope` 可查离院；修复通用路径忽略 `statusEnumIn` |
| v2.4 | 2026-10-29 | **代码先行回写**：IF-01 诊断快照开启回显；余额与护士站同口径（待结算扣减 + 反结待再结展示） |
| v2.3 | 2026-10-29 | **代码先行回写**：**BR-IP-SUR-WS-007**：手术统计排除 `nurse-pricing`/`anesthesia-*`，与麻醉统计互斥 |
| v2.2 | 2026-10-29 | **代码先行回写**：校对后可见性注明医生撤/删手术须本站先取消执行（**BR-IP-SUR-REVOKE-001**） |
| v2.1 | 2026-10-29 | **代码先行回写**：IF-01 患者卡片补齐费用性质/险种/诊断/余额/病房/医护（对齐护士站主信息；`SurgeryAnesthWorkstationPatientQueueItemDto`） |
| v2.0 | 2026-10-29 | 全量 AS 骨架 §1～9；IF-00～07；护士站手麻迁出；对齐 **InpatientSurgeryWorkstationAppService** |
| v1.1 | 2026-10-29 | 手麻科室筛选 + 队列 |
| v1.0 | 2026-10-29 | 初版要点 |
