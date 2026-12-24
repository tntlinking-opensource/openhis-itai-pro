# 门诊药房日结 · 应用服务设计（AS）

> **文档职责**：门诊药房日结作业页的 IF / BR / 编排权威。  
> **页面边界**：发药管理 → **门诊药房日结** — 时分秒窗 + **单药房** + **发药人多选** → 大类/品规主区 → 待交明细弹窗 → 提交（`OP_PHARMACY`/`SUBMITTED`）→ 撤回；审批在 **AS-FIN-CS-001**。  
> **边界真源**：DD 交账日结改造 **v1.5.10** + **DM-FIN-003 v3.0** + **DM-MED-002**（`cashier_settlement_id`）。
> **菜单**：**发药管理** → **门诊药房日结**（Flyway **V15**）。
> **编码**：AS-OP-PHA-006 · **版本**：v1.20 · **日期**：2026-11-27  
> **DOC-CONFLICT→已按 DD 收敛**：售价账单缺失**禁止**回落批号价、须报错——`DD-药耗售价策略-批号与目录互斥-2026-11` / 报表 DD v1.26

---

## 1. 场景概述

### 1.1 目标与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | 初始化（**岗位管辖药房下拉** + **药师岗发药人下拉**）；按时间窗+单药房查询（大类固定四行净额、品规净额、待交笔数）；弹窗勾选发/退明细；提交挂载 dispense；撤回待审；**管辖药房交账历史**；漏交硬栏 |
| **在外** | 发药/退药作业页；交账审批；住院药房日结；耗材日结；收款日结 |
| **涉及域** | **CashierSettlement**；**MedicationDispense**；药品目录（展示）；**ChargeItem**（主区售价）；**ChargeItemDefinition**（主区进价批号价；头表 `total_income` = 售价合计） |
| **编排权威** | 本文 §2、§4；领域 **BR-CS-*** |
| **后置** | 头 `SUBMITTED`；勾选 dispense 已挂载 |

### 1.2 角色与关键动作

| 角色 | 关键动作 |
| --- | --- |
| **药房人员** | 选窗+药房+发药人 → 查询 → **确认交账 → 弹窗勾选 → 确认** → 待审撤回 |
| **财务** | 审批见 **AS-FIN-CS-001** |

### 1.3 术语与口径约定

| 术语 | 口径 |
| --- | --- |
| **范围键** | `location_id` 必填，一次只交一个药房；`org_id` 可空 |
| **管辖药房** | 岗位 `pharmacyLocationList`（`adm_pr_assign.location_id`）经 `CurrentManagedLocationIdsResolver` 收窄；下拉/查询/提交/撤回/历史同源，**不用人手工控权** |
| **时间轴** | `dispense_time`；空 → 报错（**BR-CS-014**） |
| **完成态** | 正向 COMPLETED + 退药 REFUND+REFUNDED；一发一退两行 |
| **主区金额** | 窗内全部完成态（**含已挂载**）净额；大类固定 `2/1/4/3`（**不展示净数量**）；品规按「药品+进售单价」分桶，**有事实即展示**（一发一退净 0 仍出一行）；品规区为**销售排名**，默认按售价总额降序，表头可对净数量/售价总额点选升序或降序 |
| **品规重点药/类型筛选** | 页初始化下发 `keyDrugTypeOptions`（四旗）、`medicinePropertyOptions`（麻/精）、`categoryOptions`（药品目录类型：西药/中成药等）；预览品规行回传药典四旗 + 药品性质码 + `categoryCode`；各框空=不限，同时选 AND（仅影响展示/导出排名，不改大类与待交口径） |
| **进/售读价** | **售价** = 发放锚点账单 `ChargeItem` 行额（有账单不回放）；**退药写路径不生成自身账单（设计）**，读侧补原正向发放售价再取负（`PharmacyDispenseRecordChargePricingAssembler#supplementRefundPricingFromOriginMedicationRequests` / 日结 `supplementMissingRefundSalePricing`，与发药报表同管线，**#4M-RFND**；**同数量总额绝对值与正向一致**）；**原正向仍不可得 → 报错**（**禁止**回落批号 `LOT_NUMBER_PRICE` / 目录 `SALE`；见 `DD-药耗售价策略-批号与目录互斥-2026-11`）。**进价** = 批号 `LOT_NUMBER_COST`（包装锚）按发药 `unitCode` 分支计行额：包装单位→`包装价×包装数量`；拆零→满包×包装价+零头单步（BR-MON-PKG-001 / `ChargeItemPackageUnitRatioSupport`）；仅调价明细批号与发药批号一致时回放；禁止串批；无调价不查 history；**禁止**回落 `PURCHASE`；**禁止** `lineTotal(包装进价, 数量)` 不判单位；品规按 `medicationId`+进/售单价分桶后先结算 2 位；大类 = 下属品规已结算额之和 |
| **待交笔数** | `pendingCount`：仅 `cashier_settlement_id IS NULL` 的源行条数（一发一退=2） |
| **发药人下拉** | 页初始化 `practitionerOptions`：平台角色 **`ROLE_PHARMACIST`**（`excludePlatformAdmin=false`，保留挂药师岗的平台 admin）；**多选、非必选**（空=不按人）；查询后合并窗内实际发药人；**不**因 `ROLE_ADMIN` 身份单独入池 |
| **头表 total_income** | **售价合计** = 主区各大类售价总额之和（含退药补价取负后轧差；批号/账单同口径；预览=窗内含已交；提交=勾选行；**不**读账单 payment；**不为**售价−进价利润） |
| **人不硬筛漏交** | 漏交扫描**不按人**；人选仅软筛与 `practitioner_ids` 快照 |

### 1.4 本期范围与非目标

| 类别 | 内容 |
| --- | --- |
| **本期** | IF-OP-PDC-01～05 |
| **非目标** | 耗材；审批页能力；交账态拦截退药 |

### 1.5 领域清单

| 聚合 | 职责 | DM |
| --- | --- | --- |
| CashierSettlement | 提交/撤回 | DM-FIN-003 |
| MedicationDispense | 候选/挂载/清挂载 | DM-MED-002 |

### 1.6 业务规则（BR-*）

| 规则 ID | 描述 | 绑定 IF |
| --- | --- | --- |
| **BR-OP-PDC-001** | 候选/漏交 = type `OP_PHARMACY` + 时间窗 + `location_id` + 未挂载 + 完成态；人选不进漏交硬过滤 | 02、03 |
| **BR-OP-PDC-002** | 主区大类/品规含已交；**待交笔数 `pendingCount`** 仅未挂载源行条数（**BR-CS-011/012**：一发一退=2，净额可为 0 仍交账）；品规净 0 **仍展示**，**不得**因此把笔数算成 0 | 02 |
| **BR-OP-PDC-003** | 大类固定四码、**不展示净数量**；品规按 `medication_id`+进/售单价分桶（单价一致才合并）；有发药事实即展示（含净 0）；列含进/售单价与总额；**售价**=发放锚点账单 `ChargeItem`，缺则批号 `LOT_NUMBER_PRICE`（同批号调价回放；禁 `SALE`）；**进价**=批号 `LOT_NUMBER_COST` 按 `unitCode` 分支（包装×数量 / 拆零满包+零头；仅同批号调价回放；禁止串批；**禁止**参考价；**禁止**不判单位直乘）；品规进价一律 `sumThenPurchaseSettle`（3 位）、售价 2 位；大类=品规加总；弹窗明细同口径 | 02 |
| **BR-OP-PDC-010** | 品规销售排名：表头对**净数量**、**售价总额**支持升/降序（标准列排序，二者点击切换）；支持按重点药类型（基药/监控/集采/抗生素，`KeyDrugType`）、药品性质（麻/精）与**药品类型**（`medication_category_code`：西药/中成药等）筛选；筛选与排序仅作用于品规展示/打印导出，不改变大类汇总与 `pendingCount`/`total_income` | 01、02 |
| **BR-OP-PDC-004** | 漏交硬栏 **BR-CS-020/021**：仅提交 Gate 拒绝；**不**灰确认入口、**不**挡弹窗勾选（须「查询→确认交账→弹窗勾选→确认」） | 02、03 |
| **BR-OP-PDC-005** | 提交 → SUBMITTED + 挂载；`payment_count`=挂载行数 | 03 |
| **BR-OP-PDC-006** | 提交与撤回均须当前人挂药师岗（`ROLE_PHARMACIST` / `adm_pr_assign`）；撤回另须 SUBMITTED（**BR-CS-031**）。财务只在交账审批通过或驳回 | 03、04 |
| **BR-OP-PDC-007** | 交账态不拦截退药（**BR-CS-035**） | — |
| **BR-OP-PDC-008** | 发药人下拉多选、**非必选**：岗池仅 **`ROLE_PHARMACIST`**（`pageActivePractitionersForPlatformRole(..., excludePlatformAdmin=false)`）；日结显式保留挂药师岗的平台 admin（相对业务选型下拉默认剔除，见 **B.6.3.1**）；查询后窗内发药人合并进下拉；漏交不按人；**不**因 `ROLE_ADMIN` 身份单独入池 | 01、02 |
| **BR-OP-PDC-009** | 药房下拉 / 查询·提交·撤回·交账历史均须落在当前登录者**岗位管辖启用药房**内；越权 `locationId` 拒绝（EX-OP-PDC-102）；无可视药房时历史空页 | 01～05 |

---

## 2. 页面与接口总览（契约概览）

| IF 编号 | 用户动作 | 接口语义 | 读/写 | 关键状态变化 |
| --- | --- | --- | --- | --- |
| IF-OP-PDC-01 | 进入页 | 默认窗、**管辖药房下拉**、**药师岗发药人下拉**、**重点药类型/药品性质/药品类型下拉** | 读 | — |
| IF-OP-PDC-02 | 查询 | 大类/品规（含四旗）/待交笔数/明细候选/漏交提醒（可选发药人软筛）；药房须管辖 | 读 | — |
| IF-OP-PDC-03 | 确认交账 | 弹窗勾选提交挂载；药房须管辖 | 写 | 头 SUBMITTED；dispense 挂载 |
| IF-OP-PDC-04 | 撤回 | 清挂载；交账头药房须管辖 | 写 | 头 WITHDRAWN |
| IF-OP-PDC-05 | 交账历史 | 按提交时刻窗分页；**仅管辖药房** | 读 | — |

---

## 3. 缺口跟踪（Gap）

| Gap ID | 类型 | 说明 | 状态 |
| --- | --- | --- | --- |
| GAP-OP-PDC-001 | DM 写能力 | MedicationDispense attach/clear + QS 药房交账候选 | **已关闭**（领域 dispense 挂载 + 药房候选 QS 已成码） |
| GAP-OP-PDC-002 | DM 写能力 | CashierSettlement 审批流四写（DM v3.0） | **已关闭**（submit/withdraw 共用 DM v3.0；approve/reject 见 **AS-FIN-CS-001**） |

---

## 4. 接口编排说明书（业务步骤）

### IF-OP-PDC-01 初始化

返回默认时间窗、**岗位管辖启用药房下拉**（`CurrentManagedLocationIdsResolver#narrowActiveLocationsByManaged`）、**`practitionerOptions`（ROLE_PHARMACIST）**、**`keyDrugTypeOptions` / `medicinePropertyOptions`（与 AS-RPT-011 同构）**、**`categoryOptions`（术语 `medication_category_code`）**。

### IF-OP-PDC-02 查询

校验 `locationId` **且属管辖药房**（**BR-OP-PDC-009**）；按完成态+窗汇总主区（含已交，进/售按 **BR-OP-PDC-003**）；品规行回传重点药四旗 + 药品性质码 + `categoryCode`（**BR-OP-PDC-010**）；可选 `practitionerIds` 软筛；未挂载 items（弹窗列含状态/品规展示/进售）；漏交扫描（不按人）；`dispense_time` 空报错；返回 `pendingCount`。

### IF-OP-PDC-03 确认交账

打开弹窗（默认全选）→ 重锁候选 → 校验勾选 ⊆ 候选 → **须药师岗** → **管辖药房 Gate** → 漏交硬栏 → 写头 `OP_PHARMACY`/`SUBMITTED` + 快照字段 → 挂载 → 事件。非药师拒绝（EX-OP-PDC-102）。

### IF-OP-PDC-04 撤回

断言交账头药房属管辖 → **药师岗** + SUBMITTED → 清挂载 → WITHDRAWN → 事件。非药师或非待审拒绝（EX-OP-PDC-401）。

### IF-OP-PDC-05 交账历史

按 `submitted_at` 窗分页 `OP_PHARMACY` 交账单；`location_id IN` 当前管辖启用药房；无可视药房时返回空页。

---

## 5. 业务异常与用户提示

| 语义代码 | 场景 | 可重试 |
| --- | --- | --- |
| EX-OP-PDC-101 | 初始化失败 | 是 |
| EX-OP-PDC-102 | 时间窗/药房非法、**药房不在管辖范围**或**非药师提交** | 否 |
| EX-OP-PDC-103 | 查询失败 / dispense_time 空 | 是/否 |
| EX-OP-PDC-201 | 无待交明细 | 否 |
| EX-OP-PDC-202 | 漏交硬栏 | 否 |
| EX-OP-PDC-301 | 并发挂载冲突 | 是 |
| EX-OP-PDC-401 | 撤回状态不允许或**非药师** | 否 |

---

## 6. 事件语义与消费方

| 事件 | 触发 IF | 消费方 |
| --- | --- | --- |
| CashierSettlementSubmittedEvent | 03 | 审计 |
| CashierSettlementWithdrawnEvent | 04 | 审计 |

---

## 7. 非功能性需求

提交单事务；预览与提交同口径；列表金额快照提交时现算一次；主区进/售与弹窗进/售同读价管线。

---

## 8. 测试要点（业务视角）

主区含已交、待交变；分批勾选；一发一退两行；调价后**进价**与发药时刻批号进价一致（仅同批号回放）、**售价**与账单一致；大类=品规加总；漏交左侧**提交时**拦、右侧提醒（不灰确认入口）；发药人多选软筛不挡漏交；撤回后可再交；已审不影响退药；管辖西药房看不到中药房下拉/历史；伪造他库 `locationId` 查询/提交被拒。

---

## 9. 关联文档与变更历史

| 文档 |
| --- |
| `health/设计决策/DD-交账日结改造-收款与药房审批流.md` |
| `DM-FIN-003` / `DM-MED-002` |
| `AS-FIN-CS-001-交账审批.md` |
| `AS-IP-PHA-006-住院药房日结.md` |

| 版本 | 日期 | 说明 |
| --- | --- | --- |
| v1.20 | 2026-11-27 | **废止售价批号回落**：原正向/账单仍缺 → 报错；进价反查保留；见 `DD-药耗售价策略-批号与目录互斥-2026-11` |
| v1.19 | 2026-11-16 | 品规销售排名增加药品类型筛选（init `categoryOptions` + 品规行 `categoryCode`）；**BR-OP-PDC-010** 扩展；代码先行回写 |
| v1.18 | 2026-10-14 | **BR-OP-PDC-008**：日结发药岗池显式 `excludePlatformAdmin=false`；业务选型下拉默认剔 admin 见 **B.6.3.1**；代码先行回写 |
| v1.0 | 2026-07-27 | 首版：对齐 DD v1.3 |
| v1.1 | 2026-07-27 | 标记 GAP 已关闭；菜单发药管理 V15；对齐 DD v1.4 落地态 |
| v1.2 | 2026-07-27 | 漏交硬栏不灰确认入口、不挡弹窗勾选；对齐 DD v1.4.5 |
| v1.3 | 2026-07-27 | 待交笔数字段统一 `pendingCount`（禁与品规净 0 混算）；关联净收入预览回填；一发一退笔数=2 |
| v1.4 | 2026-07-27 | 发药人 `ROLE_PHARMACIST` 多选软筛；进/售改价格定义表读价；弹窗列与合计；对齐 DD v1.4.7 |
| v1.5 | 2026-07-27 | 发药人**非必选**；查询后窗内带出；岗池不含 admin 身份；对齐 DD v1.4.8 |
| v1.6 | 2026-07-28 | 大类不展示净数量；品规按药品+进售单价分桶（单价一致才合并）；净 0 仍展示；品规列增加进/售单价；对齐 DD v1.5.2 |
| v1.7 | 2026-07-29 | 进/售仅批号价（`LOT_NUMBER_COST`/`LOT_NUMBER_PRICE`）；禁止 `PURCHASE`/`SALE` 参考价；对齐 DD v1.5.7 |
| v1.8 | 2026-08-02 | **BR-OP-PDC-009**：药房下拉/交账/历史按岗位管辖收窄；登记 IF-OP-PDC-05 交账历史 |
| v1.9 | 2026-08-02 | 头表 `total_income` 改日结利润（售价合计−进价合计）；不再挂 payment 净收入 |
| v1.10 | 2026-08-06 | 主区售价改账单 `ChargeItem`；进价仅批号 `LOT_NUMBER_COST` 且同批号才调价回放（禁串批、禁售价回放） |
| v1.11 | 2026-08-12 | 进价按发药 `unitCode` 分支（包装×数量 / 拆零满包+零头）；对齐 DD-报表进售价 v1.2 / 发药报表 |
| v1.12 | 2026-08-12 | 售价账单缺失时回落批号 `LOT_NUMBER_PRICE`（同批号调价回放）；禁目录 `SALE`；对齐 DD v1.3 |
| v1.13 | 2026-08-12 | 对齐 DD：售价批号回落白名单含住院发药报表退药行；其它场景售价仍只认账单；调价回放可作用于回落路径售价 |
| v1.14 | 2026-08-17 | 头表 `total_income` / 预览金额改 **售价合计**（大类售价之和）；交账审批列表与详情同口径；不再落日结利润 |
| v1.16 | 2026-08-24 | 退药不生成自身账单为设计；补价同数量与发药总额绝对值一致；对齐 DD v1.16 / #4M-RFND |
| v1.15 | 2026-08-17 | 退药无自身账单须补原正向售价取负（与发药报表同管线）；对齐 DD-报表 v1.11 / Skill #4M-RFND |
| v1.17 | 2026-09-18 | 品规销售排名：按金额/按数量互斥倒序；重点药类型筛选（四旗+`keyDrugTypeOptions`，对齐 AS-RPT-011）；**BR-OP-PDC-010** |
| v1.18 | 2026-10-08 | **BR-OP-PDC-003**：品规/大类进价结算一律 3 位（`sumThenPurchaseSettle`，无中药第三位为 0）、售价 2 位；对齐 DD |
