# 住院费用明细 · 应用服务设计（AS）

> **文档职责**：报表中心「住院费用明细」只读契约；对齐 **AS-RPT-008**（就诊块明细 + 多维净汇总）。**≠** 护士站费用明细操作页（**AS-IP-NUR-006**）。
>
> **编码**：AS-RPT-009 · **版本**：v1.35 · **日期**：2026-12-05  
> **族边界**：`health/设计决策/DD-报表中心-发药耗材挂号费用汇总明细族.md`
>
> **DOC-CONFLICT→已按 DD 收敛**：旧述「payment 扫库 / 实收列为本期必出」已按 `health/设计决策/DD-报表中心-进售价口径与开立科室-2026-08.md` 收敛（ChargeItem-only）。**已配置有效折扣时明细 Tab 展示优惠/实收列**（对齐 **AS-RPT-008 BR-RPT-OFD-008**）。

---

## 1. 场景概述

### 1.1 目标与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | IF-RPT-IFD-01～05：初始化（含 `summaryDimensionOptions`）、多维净汇总、就诊块明细分页、导出、**明细分页进价列角**（异步 Type A） |
| **在外** | 门诊费用 **AS-RPT-008**；护士站费用 **AS-IP-NUR-006**；住院结算写路径 |
| **涉及域** | **ChargeItem**（权威）；**Encounter** / 在院上下文；**Patient**；**ProductDefinition**；**Practitioner**；fin_type；日结仍用 Payment（本页不扫） |
| **编排权威** | 对齐 AS-RPT-008：ChargeItem-only；场景 **IMP**；结算状态默认已结，可选手动「全部/待结」 |

### 1.2 角色与关键动作

| 角色 | 关键动作 |
| --- | --- |
| **住院收费 / 财务** | 汇总看多维净额 → 明细按住院就诊块看已结账单 → 导出 |

### 1.3 术语与口径约定

| 术语 | 口径 |
| --- | --- |
| **明细** | 按住院就诊分块；金额列 **进价/售价单价总价**；**已配置有效折扣**（`discountFeatureEnabled`）时另展示 **优惠金额 / 实收金额**（优惠=`|total_price|−|discount_amount|`，实收=折后应收；**BR-RPT-IFD-008** / 对齐 **BR-RPT-OFD-008**）；诊疗无进价 |
| **按患者维度合并** | 明细 Tab **默认** `lineMergeMode=BY_DEFINITION`（空/不传同默认；前端无开关）：同一就诊块内相同**产品品规+单位+售价单价**（`product_table + product_id + quantityUnit + |unit_price|`；无产品时回落定价行 `definitionId + quantityUnit + |unit_price|`）净合计数量与金额（退费数量取负），并过滤收退完全抵消的全 0 合并行（若整块无剩余明细则跳过空就诊块）。**同品规同价合并、调价分行**（对齐汇总按品规）。不同产品（如静脉输液主项与「第2瓶加收」）仍分行。清空业务时间/开单人/执行人/收费人等逐条差异列；**分页单位仍为就诊块**（块内合并，禁止为合并再全窗物化）。显式 `LINE` 才逐条展示 |
| **数量口径** | 默认 `BY_DEFINITION`：同桶数量代数净合计；显式 `LINE`：展示各收费行落库 `quantity_value`（开立/执行业务量，**不强制为 1**）。页脚 summary 不受合并影响 |
| **父子账单** | 只认 **`parent_id` 空** 的父行/普通行；带子项诊疗子账单金额已含于父 `total_price`（**DM-ADM-011 §9.1** / **BR-CHG-009**）。明细行装配、汇总分桶、**页脚售价 SQL SUM / 日窗投影**同口径排除子项（**BR-RPT-IFD-012**），禁止与日结 fin_type / 汇总 Tab 双计 |
| **汇总** | 同 AS-RPT-008：**数量**（非科室维=收费行数量代数和；**`DEPARTMENT`=结算人次**，口径 **BR-RPT-OFD-009** / **BR-RPT-IFD-009**）、**进价单价/售价单价**（批号/账单同源）、**进价合计/售价合计**；维同 AS-RPT-008；**不展示行数**。**`PATIENT` 同 AS-RPT-008 BR-RPT-OFD-010 / BR-RPT-IFD-011**：按就诊分桶并挂医保分摊四列与类别列 |
| **筛选** | 时间窗（前端 `datetimerange`）、**开立科室**（`requesting_org_id`）、大类/细分类等 |
| **筛选** | 时间窗、科室、大类/细分类、患者、项目、收费人、**费用性质**；REFUND Tab 恒空 |
| **明细列** | 明细行 **费用性质** = `ChargeItem.account_id → Account.contract_no → fin_contract`（转自费后跟新账户）；**医疗类别**仍取主诊断 med_type；不覆盖行内 `insuranceTypeDisplay` |
| **开单医生** | 仅账单锚定 **医生开立** Request（`generate_source=doctor-prescription`）的 `requester_id`；护士划价 / 自动滚费等 **不回填**（留空）；与门诊同构 |
| **收费人** | 仅结算/退费完成写入的 ChargeItem **`enterer_id`**（待结留空；禁止用开单人/执行人冒充） |
| **执行人** | **临嘱/长嘱同口径**：有 `procedure_id` 时取 Procedure 主执行人；耗材取 DeviceDispense 发放/配药人；**不再**回落收费行操作人戳 |
| **时间** | **已结**按 ChargeItem **`entered_date`**；**待结**按 **`occurrence_time`**（禁止扫 Procedure/发放轴；禁止扫 Payment） |
| **结算状态** | `SETTLED`（空/默认）/ `PENDING_SETTLEMENT` / `ALL`（已结+待结并集）；init 下发选项；**默认已结算** |
| **导出** | 仅当前 Tab |

### 1.4 本期范围与非目标

| 类别 | 内容 |
| --- | --- |
| **本期** | IF-RPT-IFD-01～04；报表中心挂载 |
| **非目标** | 护士站在院操作；门诊；未结算为主入口 |

### 1.5 领域清单（聚合 + 职责 + DM 路径）

| 聚合 | 职责 | DM |
| --- | --- | --- |
| **ChargeItem** | 住院费用行 | `DM-ADM-011` |
| **PaymentReconciliation** | 收退时间与金额 | `DM-FIN-002` |
| **Encounter** | 住院就诊块 | `DM-ADM-002` |
| **ProductDefinition / Practitioner** | 展示 | 对应 DM |

### 1.6 业务规则（BR-*）

| 规则 ID | 描述 | 绑定 IF |
| --- | --- | --- |
| **BR-RPT-IFD-001** | 仅 IMP；ChargeItem-only；按结算状态白名单（默认仅 SETTLED；ALL=SETTLED∪PENDING；待结走 occurrence） | 02～04 |
| **BR-RPT-IFD-010** | 结算状态筛：空→SETTLED；`ALL`→已结+待结；待结装载/列业务时间=occurrence；**禁止**先扫执行记录再反查账单 | 01～04 |
| **BR-RPT-IFD-002** | 明细按就诊块分页；金额列对齐门诊费用明细（进价/售价单价总价；折扣列见 **BR-RPT-IFD-008**） | 03、04 |
| **BR-RPT-IFD-003** | 汇总按所选维净进价 / 净售价（默认 `PATIENT`；另支持 `FIN_TYPE` / `DEPARTMENT` / `FEE_CATEGORY` / `ITEM`，同 AS-RPT-008） | 02、04 |
| **BR-RPT-IFD-011** | **`PATIENT` 汇总**对齐 **AS-RPT-008 BR-RPT-OFD-010**（按就诊分桶 + 医保分摊四列/费用类别/人员类别/就诊号·结算日期·科室；仅汇总行就诊集合批量 SPI；不改明细分页主路径、不动 AS-RPT-013） | 02、04 |
| **BR-RPT-IFD-009** | **`DEPARTMENT` 汇总数量列=结算人次**，口径对齐 **AS-RPT-008 BR-RPT-OFD-009**（同 Assembler）：**仅已结链路**（待结算不计，即使结算状态=全部）；一人归属净售价最大开立科室；各科加总=页脚；其它维数量仍为 `quantityValue` 代数和 | 02、04 |
| **BR-RPT-IFD-004** | 导出仅当前 Tab | 04 |
| **BR-RPT-IFD-014** | 明细导出就是页面的复制：已结导出行在已装载账单上收窄到页面页脚同一批父行（含反结源剔除，禁止再查全日窗投影）；未截断时末行「合计」抄页面页脚的售价/优惠/实收；支付头抹零按就诊追加「优惠抹零」独立行（与门诊 **BR-RPT-OFD-011** 同口径；**禁止**怼进普通项目）。进价合计仍只走页面异步列角。截断则不附全窗页脚 | 04 DETAIL |
| **BR-RPT-IFD-005** | 时间窗必填且 `dateFrom≤dateTo`；前端 `datetimerange`；Request 仍为 `String dateFrom/dateTo`（`yyyy-MM-dd HH:mm:ss`，兼容仅日期）；仅日期时起补 `00:00:00`、止补 `23:59:59`；默认当日 `00:00:00～23:59:59` | 01～04 |
| **BR-RPT-IFD-006** | **禁止**复用护士站费用明细 IF 作为本报表契约 | 全文 |
| **BR-RPT-IFD-007** | 明细 `lineMergeMode`：**空/不传默认 `BY_DEFINITION`**；显式 `LINE` 不合并；`BY_DEFINITION` 仅块内按**产品+单位+售价单价** `product_table+product_id+quantityUnit+|unit_price|` 净合并（无产品回落 definitionId+单位+单价；退费数量取负），并过滤全 0 抵消行及由此产生的空就诊块；页脚/汇总/进价列角与合并无关；非法码 → EX-RPT-IFD-102 | 03、04 DETAIL |
| **BR-RPT-IFD-008** | 已配置 ACTIVE `cus_charge_discount_config` 时展示折扣相关列（配置本身即开关）。IF-01 下发 `discountFeatureEnabled`；true 时明细/汇总页脚可出 **优惠合计**。住院汇总走账单合成上下文（无 paymentId），**PATIENT 行不写 0 冒充无优惠**；页脚优惠在不扫 Payment 时为 0。其它汇总维行上不摊，未截断的汇总导出末行抄页脚。门诊按患者优惠见 **AS-RPT-008**。日结优惠仍走 **BR-IP-DCL-031**；false 时不展示 | 01～04 |
| **BR-RPT-IFD-012** | **院内合计只计父行**：`entered_date` / `occurrence_time` 日窗谓词、页脚售价 `SUM(total_price)`、硬筛投影均 **`parent_id IS NULL`**；明细行/汇总分桶同排除。带子项子账单金额已含于父行，计入子项会与汇总 Tab、日结总收入双计（对齐 **DM-ADM-011 §9.1**） | 02～05 |
| **BR-RPT-IFD-013** | **进价列角须剔反结源**：IF-05 / `FeeDetailMatchedScopePurchaseTotalSupport` 装载命中收费行后，须排除 `inpatientReverseSettledSourceChargeItemIds`（日窗内 `INPATIENT_CLINIC+REFUNDED` 且挂 `relation_id` 的支付快照源 id；源行仍为 `SETTLED`，**BR-IP-RVS-011**）。与页脚售价 SQL SUM、汇总 Tab 装载同口径；无硬筛按就诊日窗重装时尤易漏剔，漏剔则明细进价高于汇总 | 03、05 |

---

## 2. 页面与接口总览（契约概览）

| IF 编号 | 用户动作 | 接口语义 | 读/写 | 关键规则 | 关键状态变化 | 涉及领域 | 查询服务 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| IF-RPT-IFD-01 | 进入页 | 筛选项、`discountFeatureEnabled` | 读 | BR-RPT-IFD-005、008 | 无 | 主数据 / 折扣配置 | 主数据 Query + `ChargeDiscountApplySupport` |
| IF-RPT-IFD-02 | 汇总 | 多维净金额（`summaryDimension`）；科室维数量=结算人次（**BR-RPT-IFD-009**） | 读 | BR-RPT-IFD-001、003、005、009 | 无 | ChargeItem / Payment | `summarizeInpatientFeeDetailByFinType` + 应用层多维装配（已落地） |
| IF-RPT-IFD-03 | 明细 | 就诊块分页（默认块内品规合并）+ `discountFeatureEnabled` | 读 | BR-RPT-IFD-001～002、005、007、008 | 无 | 同上 | `pageInpatientFeeDetailEncounterBlocks`（已落地） |
| IF-RPT-IFD-04 | 导出 | 当前 Tab | 读 | BR-RPT-IFD-004、007、008 | 无 | 同上 | 同当前 Tab |
| IF-RPT-IFD-05 | 明细进价列角 | 与 IF-03 **同筛选**异步回填全命中 scope 进价合计（Type A）；**须剔反结源**（**BR-RPT-IFD-013**） | 读 | BR-RPT-IFD-005、012、013 | 无 | ChargeItem / 批号进价 | `FeeDetailMatchedScopePurchaseTotalSupport` |

---

## 3. 缺口跟踪（Gap）

| Gap ID | 缺口类型 | 文件 + 章节 | 缺什么 / 不一致点 | 关闭条件 | 影响 IF | 优先级 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| GAP-RPT-IFD-001 | QueryService 能力 | `DM-ADM-011` §6.2.33～34 | 缺住院费用明细就诊块分页与 fin_type 净汇总（报表口径） | DM 补齐 + 实现 | 02～04 | P0 | **已关闭** |

### 3.1 Gap 关闭落点（2026-07-21）

| Gap ID | DM 章节 | Java 落点 |
| --- | --- | --- |
| GAP-RPT-IFD-001 | `DM-ADM-011` §6.2.33～34 | `ChargeItemQueryService#pageInpatientFeeDetailEncounterBlocks` / `#summarizeInpatientFeeDetailByFinType` |

> `queryInpatientCostDetails` 等护士站/单就诊视图 **不能**直接替代本报表（报表走 **ChargeItem-only** scope，**禁止扫 Payment**）。

---

## 4. 接口编排说明书（业务步骤）

### IF-RPT-IFD-01～04

与 **AS-RPT-008 §4** 同构，场景改为住院；异常 **EX-RPT-IFD-101～104**。

---

## 5. 业务异常与用户提示

| 语义代码 | 场景 | 用户提示方向 | 可重试 |
| --- | --- | --- | --- |
| EX-RPT-IFD-101 | 初始化失败 | 页面配置加载失败 | 是 |
| EX-RPT-IFD-102 | 日期非法 | 请选择有效查询日期 | 是 |
| EX-RPT-IFD-103 | 查询失败 | 查询失败 | 是 |
| EX-RPT-IFD-104 | 导出失败 | 导出失败 | 是 |

---

## 6. 事件语义与消费方

**本期无领域写操作。**

---

## 7. 非功能性需求

同 **AS-RPT-008 §7**（一个月正常窗：明细分页 DB encounter 分页 + 仅本页装载；**禁止**满月 `ChargeItem` 实体预载；页脚售价 SQL SUM / 投影合计）。

**住院附加**：结算状态含待结但窗内无待结命中时，回落已结-only DB 分页；无行级硬筛时禁止为页脚售价全窗装投影（SQL SUM）。明细默认 `BY_DEFINITION`，避免按月/按年查询时逐条铺开拖垮前端。页脚售价 / 日窗投影谓词须 **`parent_id IS NULL`**（**BR-RPT-IFD-012**），与汇总 Tab 排除子项一致。页脚售价与 IF-05 进价列角均须扣同窗反结源 SETTLED（**BR-RPT-IFD-013** / **BR-IP-RVS-011**）。

**进价列角（对齐 AS-RPT-008 / DD §2.4）**：明细 Tab=IF-RPT-IFD-05（与 page 同筛选，Type A；**BR-RPT-IFD-013** 剔反结源）；汇总 Tab=当次汇总行进价加总（Type B，汇总装载已剔反结源）。两边进价须对平。

---

## 8. 测试要点（业务视角）

| 类别 | 要点 |
| --- | --- |
| **对齐** | 金额列与门诊费用明细一致 |
| **隔离** | 与护士站费用页筛选/状态不同 |
| **汇总** | 所选维净额冲减退费 |
| **父子** | 含带子项诊疗结算日：明细页脚实收/售价合计 = 汇总 Tab 售价合计 = 日结总收入（同窗）；**不得**因计入 `parent_id` 子行虚高 |
| **反结** | 同窗有住院反结时：明细页脚进价合计 = 汇总 Tab 进价合计；**不得**把反结源 `SETTLED` 药耗进价再计入 IF-05（**BR-RPT-IFD-013**） |
| **合并** | 默认 `BY_DEFINITION`：同就诊同产品编码多行（含不同定价行）→ 1 行且数量相加；主项与加收项（不同 product）仍分行；显式 `LINE` 数量=落库值 |

---

## 9. 关联文档与变更历史

| 类型 | 路径 |
| --- | --- |
| 对称 | `AS-RPT-008-门诊费用明细.md` |
| 隔离 | `AS-IP-NUR-006-住院护士站费用明细.md` |
| SDD | `AS-RPT-009-住院费用明细-SDD.md` |

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| v1.33 | 2026-12-04 | **BR-RPT-IFD-008**：汇总导出末行抄页脚；住院合成上下文无 paymentId，按患者行不写 0 冒充无优惠。门诊按患者优惠见 AS-RPT-008；代码先行回写 |
| v1.35 | 2026-12-05 | **BR-RPT-IFD-014**：导出支付头抹零按就诊拆「优惠抹零」独立行（禁止怼进普通项目）；代码先行回写 |
| v1.34 | 2026-12-05 | **BR-RPT-IFD-014**：导出明细售价/优惠/实收全部拨齐页脚（禁止只对齐售价；与门诊 **BR-RPT-OFD-011** 同口径）；代码先行回写 |
| v1.32 | 2026-12-04 | **BR-RPT-IFD-014**：已结导出收窄到页面页脚同一批父行；末行抄页面页脚（含优惠/实收/进价）；代码先行回写 |
| v1.31 | 2026-12-04 | **BR-RPT-IFD-008/014**：查询/汇总/**导出**热路径均不扫 Payment；导出仅售价长尾两位对齐（去掉页脚拨行/轻量优惠合计）；代码先行回写 |
| v1.30 | 2026-12-04 | **BR-RPT-IFD-008**：查询/汇总热路径去掉 Payment 叠优惠（性能）；优惠轻量合计仅导出按需；代码先行回写 |
| v1.29 | 2026-12-04 | **BR-RPT-IFD-014**：导出明细行对齐页脚（Σ明细=合计行）；代码先行回写 |
| v1.28 | 2026-12-04 | **BR-RPT-IFD-008/014**：住院页脚优惠叠同日窗 Payment（DISCOUNT→头）；明细导出末行追加与页面同口径合计；与日结/医保费用明细三方对账；代码先行回写 |
| v1.27 | 2026-12-04 | 对齐 AS-RPT-008 v1.27（`ITEM` 产品锚点+单价分桶、全 0 抵消行过滤、`PATIENT` 一就诊一行、项目级检索不挂整单医保列）；**BR-RPT-IFD-007**：明细块内合并纳入售价单价（同品规调价分行对齐汇总）并过滤全 0 抵消行与空就诊块；明细金额符号：非退费支付单里落库即负的冲销行保持负号（见 AS-OP-FIN-005 **BR-OP-FDT-012**）；代码先行回写 |
| v1.26 | 2026-11-26 | **BR-RPT-IFD-014**：明细导出售价总价仍 2 位，导出前对齐 `sumThenSettle`；对齐 DD v1.25 |
| v1.25 | 2026-11-12 | **BR-RPT-IFD-013**：IF-05 进价列角剔反结源 SETTLED，与页脚售价/汇总进价对平；代码先行回写 |
| v1.24 | 2026-11-10 | **BR-RPT-IFD-012**：明细页脚/日窗 SQL 排除 `parent_id` 子项，与汇总 Tab、日结总收入对齐（修复父子双计）；代码先行回写 |
| v1.23 | 2026-11-03 | 汇总默认 `PATIENT`；PATIENT 列序编码→患者、去掉数量列（对齐 AS-RPT-008 v1.24）；代码先行回写 |
| v1.22 | 2026-11-03 | **BR-RPT-IFD-011**：`PATIENT` 按就诊分桶并挂医保分摊四列/类别列（对齐 AS-RPT-008 **BR-RPT-OFD-010**）；代码先行回写 |
| v1.21 | 2026-11-02 | 纠偏：恢复汇总行级进价（禁止为提速清空进价列）；IMP class 下推过滤保留 |
| v1.20 | 2026-11-02 | 汇总性能：IMP 就诊 class 下推过滤；汇总曾跳过批号进价（已由 v1.21 纠偏） |
| v1.19 | 2026-11-02 | **BR-RPT-IFD-010**：恢复结算状态「全部」；默认已结；待结仅 occurrence 账单轴（禁 Procedure）；代码先行回写 |
| v1.18 | 2026-11-02 | **BR-RPT-IFD-007**：明细默认 `BY_DEFINITION`（空同默认；前端去掉合并开关）；混合轴无待结回落已结 DB 分页、无硬筛售价 SQL SUM；代码先行回写 |
| v1.19 | 2026-11-02 | **BR-RPT-IFD-009**：禁计待结算 + 一人一科归属（对齐 AS-RPT-008 v1.22）；代码先行回写 |
| v1.18 | 2026-11-02 | **BR-RPT-IFD-009** 纠偏：患者去重 + 页脚全窗去重（对齐 AS-RPT-008 v1.21）；代码先行回写 |
| v1.17 | 2026-11-02 | **BR-RPT-IFD-009**：按科室汇总数量列改为结算人次（对齐 AS-RPT-008 **BR-RPT-OFD-009** / v1.20）；代码先行回写 |
| v1.16 | 2026-11-02 | **BR-RPT-IFD-008**：金额/抹零优惠不摊行；明细/汇总页脚优惠=支付头去重；对齐 AS-RPT-008 v1.19；代码先行回写 |
| v1.15 | 2026-10-22 | 汇总维增 `PATIENT`（按患者净进价/净售价）；对齐 AS-RPT-008 |
| v1.14 | 2026-10-08 | **BR-RPT-IFD-007**：`BY_DEFINITION` 合并键改为产品品规优先（修复同项目多定价行合并不生效）；明确 LINE 数量=落库值非强制 1；块内 chargeItemId 去重 |
| v1.13 | 2026-10-06 | IF-03 分页响应同步 `discountFeatureEnabled`，避免明细表先挂后补列失败 |
| v1.12 | 2026-10-06 | **BR-RPT-IFD-008**：已配置有效折扣时明细 Tab/导出展示优惠金额、实收金额；init `discountFeatureEnabled`；对齐 AS-RPT-008 **BR-RPT-OFD-008** |
| v1.11 | 2026-09-09 | 明细可选 **按患者维度合并**（`lineMergeMode=BY_DEFINITION`）：同就诊块内同 definition 净合计；BR-RPT-IFD-007；性能：块内合并、分页单位不变 |
| v1.10 | 2026-09-02 | **时间窗**：前端 `datetimerange`；Request 仍为 `String dateFrom/dateTo`（`yyyy-MM-dd HH:mm:ss`，兼容仅日期）；默认当日 `00:00:00～23:59:59`（BR-RPT-IFD-005） |
| v1.9 | 2026-08-12 | 开单医生仅医生开立 Request；划价/滚费不回填；明细/导出增 **执行人**（临嘱/长嘱均优先 Procedure 主执行人） |
| v1.8 | 2026-08-11 | 汇总 Tab 多维对齐 AS-RPT-008；init `summaryDimensionOptions` |
| v1.7 | 2026-08-11 | §7：同 AS-RPT-008，禁止满月实体预载；DB/混合轴分页 + 本页装载 |
| v1.6 | 2026-08-11 | §7：同 AS-RPT-008，页脚售价预载轻量加总、禁止再全窗物化 |
| v1.5 | 2026-08-06 | 诊疗/挂号进价=账单价（对齐 AS-RPT-008 / AS-OP-FIN-005 v1.5） |
| v1.0 | 2026-07-21 | 首版 |
| v1.4 | 2026-08-03 | 药耗进价纠偏：批号价；对齐 AS-RPT-008 / AS-OP-FIN-005 v1.4 |
| v1.3 | 2026-08-02 | **费用性质**展示/筛选改跟收费行 `account_id→contract_no`（对齐 AS-RPT-008 v1.3） |
| v1.2 | 2026-07-28 | 增 **费用性质** 筛选与就诊块列 **费用性质、医疗类别**（对齐 AS-RPT-008 v1.2） |
| v1.1 | 2026-07-21 | 应用层已落地；§2 查询服务列对齐实现 |
