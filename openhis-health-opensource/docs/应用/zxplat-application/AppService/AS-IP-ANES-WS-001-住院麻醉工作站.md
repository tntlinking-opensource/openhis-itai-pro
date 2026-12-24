# 住院麻醉工作站 · 应用服务设计（AS）

> **文档职责**：麻醉师**麻醉工作站**契约——手麻科室队列、**麻醉申请**开立/签发/撤回、麻醉医嘱校执/发药、麻醉划价与麻醉费用统计；与护士站/医生站麻醉 Tab 分轨。
>
> **编码**：AS-IP-ANES-WS-001 · **版本**：v1.10 · **日期**：2026-11-05

---

## 1. 场景概述

### 1.1 目标与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | IF-IP-ANES-WS-00～13（见 §2） |
| **在外** | 医生**手术**申请（**AS-IP-DOR-012**）；**手术本体**校执（**AS-IP-SUR-WS-001**）；普通护士站（**不含**麻醉业务，**v0.28**）；医生站「麻醉」Tab（已关闭，见 **`住院手术-已定业务口径` v0.25**） |
| **涉及域** | Encounter；ServiceRequest（麻醉项目 AA 前缀）；MedicationRequest（麻醉药品同 AR）；Procedure；ChargeItem；MedicationDispense |
| **编排权威** | 本文 **§2、§4**；产品口径 **v0.34**（麻醉医师下拉含住院出诊医生） |

### 1.2 角色与关键动作

| 角色 | 关键动作 |
| --- | --- |
| **麻醉师** | 选手麻科室 → 查队列（默认**已校手术**患者）→ 只读看手术 → **开立/签发麻醉** → **校对/执行**麻醉医嘱 → **麻醉划价** → **麻醉费用统计** |
| **系统** | 队列与手术站同源 Support；麻醉 CRUD **复用**原手麻申请编排（经本站 App 暴露）；校执/划价/统计委派护士站写核与读核并带**麻醉域**范围 |

### 1.3 术语与口径约定

| 术语 | 口径 |
| --- | --- |
| **麻醉申请** | 申请单号 **AA 前缀**；麻醉项目与麻醉药品**平级**、无 basedOn 主子；可选「关联手术」回写 `nestedAnesthesiaPrescriptionNo` |
| **队列门槛** | 默认 `VERIFIED_SURGERY`（巡回已校手术）；`includeAllPatients` 放宽队列，右侧手术仍只读已校 |
| **麻醉校执** | 复用 **AS-IP-NUR-003/004**，范围 `anesthesiaApplyOnly=true`；写路径置麻醉站旁路（目标态，与手术站对称） |
| **麻醉划价** | **直接划价**（无父项、不挂 AA）；Charge **`anesthesia-pricing`**（**BR-IP-PRC-037** 麻醉侧）；耗材选品取药模板键=**登录麻醉室**（麻醉室为住院分类、在取药科室自配候选房；**BR-IP-PRC-017** 麻醉例外），**不**跟患者住院科室；与护士站普通划价 **`nurse-pricing`** / 手术划价 **`surgery-pricing`** **互不影响**（分码+取房键分轨） |
| **麻醉开药** | 麻醉药品 `MedicationRequest.org_id`=**登录麻醉室**（与选品库存/发药取药模板同轴），**不**写患者住院科室、**不**改医生站开药；麻醉室须预先在取药科室配置候选药房 |
| **麻醉统计** | **AS-IP-NUR-006** 等价 `anesthesiaStatisticsOnly=true`；**仅** `anesthesia-execute` / `anesthesia-pricing`（及 AA 存量非异域费用）；**排除** `nurse-pricing` / `surgery-pricing` / `surgery-execute`（**BR-IP-ANES-WS-007** / **BR-IP-CDT-022**） |

### 1.4 本期范围与非目标

| 类别 | 内容 |
| --- | --- |
| **已落地** | IF-IP-ANES-WS-00、01（`InpatientAnesthesiaWorkstationAppService`）；前端「麻醉划价」Tab 直接划价（无父项，`anesthesia-pricing`，复用 IF-IP-PRC-02/05/06） |
| **目标态** | IF-02～13（麻醉 CRUD 委派 `InpatientDoctorStationSurgeryAnesthAppService`；校执/划价/统计挂接） |
| **非目标** | 医生站麻醉 Tab；护士站麻醉筛选/手麻计费 Tab；手术本体校执 |

### 1.5 领域清单（聚合 + 职责 + DM 路径）

| 聚合 | 职责摘要 | DM 路径 |
| --- | --- | --- |
| **ServiceRequest** | 麻醉项目 SR | `DM-WKF-004` |
| **MedicationRequest** | 麻醉药品 | `DM-MED-003` |
| **Procedure** | 麻醉执行/划价 | `DM-CLN-004` |
| **ChargeItem** | `anesthesia-execute` / `anesthesia-pricing` | `DM-ADM-011` |
| **Encounter** | 手麻科室轴 | `DM-ADM-002` |

### 1.6 业务规则（BR-*）

| 规则 ID | 描述 | 绑定 IF |
| --- | --- | --- |
| **BR-IP-ANES-WS-001** | 须绑定 Practitioner | 00～13 |
| **BR-IP-ANES-WS-002** | 未配手麻科室 → 空页/空 Option，不抛 | 00、01 |
| **BR-IP-ANES-WS-003** | 关联手术下拉：仅**已校**手术本体只读可见（**VERIFIED/COMPLETED** 门槛） | 02～08 |
| **BR-IP-ANES-WS-004** | 麻醉签发连带同 AR 麻醉药品；撤回对称（口径 v0.19+）。关联手术侧：麻醉已开立后医生撤/删手术须先走本站撤回（**BR-IP-SUR-REVOKE-001**） | 06、07 |
| **BR-IP-ANES-WS-005** | 校执/执行范围：仅 **AA 前缀**麻醉申请（**BR-IP-NUR-003-ANES-001** 同源） | 09、10 |
| **BR-IP-ANES-WS-006** | 麻醉**直接划价**：无父项；Charge **`anesthesia-pricing`**（**BR-IP-PRC-037** 麻醉侧；不要求 **BR-IP-PRC-036**）；耗材选品取药模板键=登录麻醉室（**BR-IP-PRC-017** 麻醉例外） | 11、12 |
| **BR-IP-ANES-WS-009** | 麻醉药品开立：`MedicationRequest.org_id`=登录麻醉室（须选登录科室）；发药/库存 Gate 按该科取药模板解析候选药房 | 05 |
| **BR-IP-ANES-WS-007** | 麻醉统计同 **BR-IP-CDT-022** 麻醉侧：`anesthesia-pricing` 进；**`nurse-pricing`/`surgery-pricing` 不进**；实现 `NurseStationCostDetailAnesthesiaStatisticsSupport` | 13 |
| **BR-IP-ANES-WS-008** | 患者队列状态同 **BR-IP-SUR-WS-008**：默认在科（不含待入科）；`stayScope` 可查离院；与已校手术门槛正交 | 01 |

---

## 2. 页面与接口总览（契约概览）

| IF 编号 | 用户动作 | 接口语义 | 读/写 | 关键规则 | 状态变化 | 涉及领域 | 查询服务 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| IF-IP-ANES-WS-00 | 打开站 / 刷新科室 | 手麻科室 Option | 读 | BR-001、002 | 无 | Org | 岗位读侧 |
| IF-IP-ANES-WS-01 | 勾选科室、在院/离院、分页 | 患者队列（默认已校手术 + 在科） | 读 | BR-001、002、008 | 无 | Encounter | 队列 Support |
| IF-IP-ANES-WS-02 | 进入患者 → 初始化 | 麻醉页字典/选项 Init | 读 | BR-003 | 无 | 术语/人员 | Init Query |
| IF-IP-ANES-WS-03 | 查询列表 | 麻醉申请单列表 | 读 | BR-003 | 无 | ServiceRequest | 手麻 Query |
| IF-IP-ANES-WS-04 | 打开单据 | 麻醉申请详情 | 读 | BR-003 | 无 | Med + Service | 手麻 Query |
| IF-IP-ANES-WS-05 | 保存 | 保存麻醉申请（项目+药品） | 写 | 关联手术、禁止附加 | DRAFT/更新 | Med + Service | — |
| IF-IP-ANES-WS-06 | 签发 | 签发麻醉申请 | 写 | BR-004 | → VERIFIED 等 | Med + Service | — |
| IF-IP-ANES-WS-07 | 撤回 | 撤回签发 | 写 | BR-004 对称 | 签退 | Med + Service | — |
| IF-IP-ANES-WS-08 | 删除 | 删除草稿麻醉单 | 写 | 草稿门控 | 软删 | Med + Service | — |
| IF-IP-ANES-WS-09 | 校对 | 麻醉医嘱校对 | 写 | BR-005 | 同 IF-IP-AUD-02 | Med/Service | — |
| IF-IP-ANES-WS-10 | 执行 | 麻醉医嘱执行/发药 | 写 | BR-005 | Procedure + Dispense + `anesthesia-execute` | 多域 | — |
| IF-IP-ANES-WS-11 | 查询已划价 | 麻醉已划价列表（`pricingChargeSourceEnum=anesthesia-pricing`） | 读 | BR-006 | 无 | Charge | 同 IF-IP-PRC-05 |
| IF-IP-ANES-WS-12 | 确认直接划价 | 麻醉直接划价写（无父项） | 写 | BR-006 | `anesthesia-pricing` | Charge | 同 IF-IP-PRC-02 |
| IF-IP-ANES-WS-13 | 查询 | 麻醉费用统计 | 读 | BR-007 | 无 | ChargeItem | 费用明细读核 |

---

## 3. 缺口跟踪（Gap）

**无待跟踪缺口**（麻醉 CRUD 编排已在 `InpatientDoctorStationSurgeryAnesthAppService` 落地；本站 App 暴露与旁路 Flag 属应用层挂接，非 Gap）。

---

## 4. 接口编排说明书（业务步骤）

### IF-IP-ANES-WS-00 / 01

同 **AS-IP-SUR-WS-001 · IF-00/01**，队列默认门槛为 **已校手术**（`VERIFIED_SURGERY`）；状态口径同 **BR-IP-ANES-WS-008** / **BR-IP-SUR-WS-008**（默认在科、可 `stayScope` 查离院）。

**IF-01 卡片字段**：与手术站共用 `SurgeryAnesthWorkstationPatientQueueItemDto` / Assembler——费用性质·险种、诊断摘要（加载 `diagnosisJson`）、余额（现金户 − 待结算，同护士站 IF-IP-NUR-02）、病区\|病房\|床、主治/责护（不含待校待执计数）。

### IF-IP-ANES-WS-02 Init

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 选中 encounterId |
| 主路径 | 委派 **initSurgeryAnesth**，消费麻醉侧选项（`doseUnitOptions`、`anesthetistOptions`、`circulatingNurseOptions` 等）。`anesthetistOptions`=`ROLE_ANESTHETIST`∪有住院出诊科室的 `ROLE_DOCTOR`（局麻/内科穿刺；含 `pyStr`/`wbStr`；排除 admin；与病案首页/嘱托手术同池，口径 **v0.34**） |
| 关键分支 | 院点禁手术申请单不影响麻醉 Init |
| 失败分支 | 就诊不可见 → 拒绝 |
| 查询侧 | 只读 |

### IF-IP-ANES-WS-03～08 麻醉申请 CRUD

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 用户在麻醉工作站操作，**非**医生站 Tab |
| 主路径 | 03～08 分别委派 **list/get/save/sign/withdraw/delete** 麻醉申请编排；保存可选关联手术并回写 nested 字段 |
| 关键分支 | 仅麻醉→手术关联；签发连带同 AR 药品 |
| 失败分支 | 校验失败、关联手术不可见 → 业务异常 |
| 查询侧 | 04/03 走手麻读模型 |

### IF-IP-ANES-WS-09 / 10 校执

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 麻醉医嘱已签发 |
| 主路径 | 列表 `anesthesiaApplyOnly=true` → 委派护士站校执写核（目标态：`anesthesiaWorkstationVerify/Execute`） |
| 关键分支 | 麻醉药品走发药；执行 Charge **`anesthesia-execute`** |
| 失败分支 | 含非麻醉行 → 拒绝 |
| 查询侧 | 同 **AS-IP-NUR-003/004** |

### IF-IP-ANES-WS-11～13 划价与统计

| 维度 | 说明 |
| --- | --- |
| 触发前提 | 已选队列患者；麻醉划价 Tab |
| 主路径 | **直接划价**确认（IF-IP-PRC-02 + `pricingChargeSourceEnum=anesthesia-pricing`）→ 已划价列表/冲销同码分轨 → 费用统计 `anesthesiaStatisticsOnly` |
| 关键分支 | **无**父项补费；与护士/手术划价互斥 |
| 失败分支 | 同 IF-IP-PRC-02/06 |
| 查询侧 | 同 **AS-IP-NUR-005/006** |

---

## 5. 业务异常与用户提示

| 场景 | 提示 | 可重试 |
| --- | --- | --- |
| 未绑定医务人员 | 无法打开麻醉工作站 | 配置后 |
| 无已校手术 | 队列默认空（可切全部患者） | 是 |
| 关联手术未校 | 不可关联未巡回校对的手术 | 否 |

---

## 6. 事件语义与消费方

麻醉签发/撤回/执行/划价领域事件 → 医嘱列表投影、费用明细读侧刷新；消费方与 **AS-IP-NUR-003/004/005/006** 相同。

---

## 7. 非功能性需求

| 项 | 承诺 |
| --- | --- |
| 权限 | **ROLE_ANESTHETIST** + 平台管理员 |
| 事务 | 签发/撤回/划价整批事务 |
| 审计 | 麻醉师 Practitioner 写校执/划价人 |

---

## 8. 测试要点（业务视角）

| 要点 | 说明 |
| --- | --- |
| 队列 | 默认仅已校手术；全部患者开关 |
| 开立 | 医生站无麻醉 Tab；本站可 save/sign |
| 护士站 | 无麻醉筛选/执行/手麻计费 |
| 划价/stat | 本站麻醉划价进麻醉统计；护士划价、手术划价均不进 |

---

## 9. 关联文档与变更历史

| 文档 | 关系 |
| --- | --- |
| `住院手术-已定业务口径.md` v0.29 | 护士站迁出；**BR-IP-SUR-REVOKE-001** |
| **AS-IP-SUR-WS-001** | 手术只读门槛 |
| **AS-IP-ANES-WS-001-SDD** | 实现 |

### 9.2 变更历史

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| v1.12 | 2026-11-11 | **口径收口**：与手术划价/护士划价**三轨互不影响**（取房键分轨+Charge 分码）；麻醉开药不改医生站；对齐 **AS-IP-NUR-005 v2.37** |
| v1.11 | 2026-11-11 | **代码先行回写**：**BR-IP-ANES-WS-006/009**：麻醉开药 `org_id`/划价耗材取药模板键均改登录麻醉室（取药科室自配）；对齐 **AS-IP-NUR-005 v2.36** / **BR-IP-PRC-017** |
| v1.10 | 2026-11-05 | **代码先行回写**：IF-02 `anesthetistOptions`=`ROLE_ANESTHETIST`∪住院出诊 `ROLE_DOCTOR`（姓名/拼音；对齐产品口径 **v0.34**） |
| v1.9 | 2026-10-29 | **代码先行回写**：**BR-IP-ANES-WS-008**：IF-01 默认在科 + `stayScope` 查离院（同手术站 BR-008） |
| v1.8 | 2026-10-29 | **代码先行回写**：IF-01 诊断快照开启回显；余额与护士站同口径（待结算扣减 + 反结待再结） |
| v1.7 | 2026-10-29 | **代码先行回写**：写核禁止麻醉作补费父项；Charge 仅显式分轨；历史不刷，已划价按 `generate_source` 进列表 |
| v1.6 | 2026-10-29 | **代码先行回写**：麻醉划价改为**直接划价**（无父项）；IF-02 增 `pricingChargeSourceEnum`；前端「麻醉划价」Tab |
| v1.5 | 2026-10-29 | **代码先行回写**：前端落地麻醉执行+划价 Tab（同手术站行内划价，Charge `anesthesia-pricing`）；护士站医嘱计费不再列麻醉父项 |
| v1.4 | 2026-10-29 | **代码先行回写**：**BR-IP-ANES-WS-007**：麻醉统计再排除 `surgery-pricing`/`surgery-execute`（与手术统计互斥） |
| v1.3 | 2026-10-29 | **代码先行回写**：**BR-IP-ANES-WS-007**：麻醉统计按 `generate_source` 分码——`anesthesia-pricing` 进、`nurse-pricing` 不进 |
| v1.2 | 2026-10-29 | **代码先行回写**：BR-004 注明关联手术撤/删依赖本站先撤麻（**BR-IP-SUR-REVOKE-001**） |
| v1.1 | 2026-10-29 | **代码先行回写**：IF-01 患者卡片字段与手术站同源补齐（费用性质/险种/诊断/余额/病房/医护） |
| v1.0 | 2026-10-29 | 全量 AS §1～9；IF-00～13；对齐队列代码 + 目标态 CRUD/校执/划价/统计 |
