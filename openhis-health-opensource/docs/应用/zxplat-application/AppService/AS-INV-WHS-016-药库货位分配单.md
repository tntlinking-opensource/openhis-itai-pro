# 药库货位分配单 · 应用服务设计（AS）

> **文档职责**：说明「药库货位分配单」页面的**接口契约（IF）**、业务语义、涉及聚合与 QueryService、规则（BR）、编排意图；作为上游契约供详细设计与实现对齐。
>
> **本文必须写**：IF 编号；用户动作与读写属性；关键校验与状态变化；Gap；异常口径；事件语义；非功能约束；业务向测试要点。
>
> **本文禁止写**：具体类名/应用方法名；Request/Response 字段明细；包路径；Mapper；伪代码；写库顺序；QueryService 字段组装规则。
>
> **页面边界**：药库业务线 — 药库人员维护 **`CABINET_LOCATION_ALLOCATION`**（与 **`SupplyType#getCode()`** 一致）货位整理申请与审批闭环：列表与详情、新建/编辑/删除、提交/撤回审批、审批同意/驳回。**执行单据（免申请）**：审批**同意**后由应用层编排 **`createTransferDelivery`（供应发放双侧）** + **`InventoryItem` 源货位减、目的货位增**（或目的无匹配行时新建）；**本库房 Σ 库存量不变**。`source_location_id` = `purpose_location_id` = 本药库；**禁止**跨库房、**禁止**调入壳单、**禁止**调用 **`createTransfer` 建调拨单**、**不进**财务审批白名单。
>
> **与库房单据通用细则**：列表聚合、审批状态机、删改提交流程与 **AS-INV-WHS-003**、**AS-INV-WHS-007** 等库房单据一致；**差异**见 **§1.3**（货位扁平行、选品源货位只读、同意仅货位间挪移）。
>
> **覆盖声明**：本稿以 **DM-WKF-006 §6.1.22** `createLocationAllocation`、**BR-SR-022**、**DD-库存货位 §6.5** 为基线；正式定稿前须与前端药库货位分配页可执行动作对照片修订 **§1.4、§2、§4、§5**。
>
> **编码**：AS-INV-WHS-016 · **版本**：v0.4 · **日期**：2026-11-19

---

## 1. 场景概述

### 1.1 目标与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | 创建 **`CABINET_LOCATION_ALLOCATION`** 草稿；维护批号级扁平行（源库存事实 + 目的货位 + 分配数量）；审批至 **同意/驳回/撤回**；可编辑态改单与删单；**同意**后同库内源货位减、目的货位增（总量不变） |
| **在外** | 药房 **`PHARMACY_LOCATION_ALLOCATION`**（**AS-INV-PHA-012**）；科室 **`DEPT_LOCATION_ALLOCATION`**（**AS-INV-DEP-015**）；调拨调入/调出壳单；财务岗位审批；追溯码专项 |
| **涉及域** | 写侧：**SupplyRequest**、**SupplyDelivery**、**InventoryItem**；主数据：**Location**（库房 + 货位 STORE）、**人员**、**SupplyStatus**、入库项目类型；读侧：**SupplyRequest**、**InventoryItem**、**ProductDefinition** |
| **跨域** | **AGREE** 后：**`createTransferDelivery`** + 同库 **`InventoryItem`** 源减目增；**禁止** `createTransfer`（建调拨单）、**禁止**生成调入壳单 |
| **编排权威** | 以本文 **§2、§4** 为准 |
| **前置（摘要）** | 所选药库须**已启用至少一货位**（形态 `STORE`、启用态）；否则不可开单、init 不展示该库 |
| **后置（摘要）** | **同意**后本库总数量不变，仅货位分布变化；**驳回/撤回** 不产生库存变动 |

### 1.2 角色与关键动作

| 角色 | 关键动作 |
| --- | --- |
| **药库制单员** | 查询列表 → 选择已启用货位的药库 → 从现库存选批号行（源货位只读）→ 填写目的货位与数量 → 保存 → 提交审批 →（必要时）撤回 |
| **药库主管/审批人** | 同意 / 驳回 |
| **管理员** | 待审核态修改或逻辑删除 |

### 1.3 术语与口径约定

| 术语 | 口径 |
| --- | --- |
| **药库货位分配单** | `type_enum`=`**CABINET_LOCATION_ALLOCATION**`（**`SupplyType#getCode()`**），**执行单据** |
| **`bus_no` 前缀** | 新建且首行未显式传入 **`busNo`** 时：**`SupplyType.busNoSeqKey`** = **`CLA`**，按日流水与其它类型分桶；无法匹配白名单时回退 **`SR`** |
| **分配库房（单端点）** | `source_location_id` = `purpose_location_id` = 本药库；列表筛选、选品、详情均对齐 **`purpose_location_id`** |
| **行字段（货位分配专用）** | **`source_location_store_id`**：源货位，**可空**（= 挂库房级存量）；由选库存**只读带回**，禁止手改语义；**`purpose_location_store_id`**：目的货位，**可空**（= 放回库房级），用户填写；**`item_quantity`**：分配数量（拆零，**>0**）；**源/目的货位不得相同**（含皆空）；同一源库存键（品+批+供应商+源货位等）可**多行**拆到不同目的货位 |
| **开单前提** | 本药库须**已启用至少一货位**；未启用货位的药库**不出现在** init 可选列表 |
| **同意入账** | 与库房其它执行单据同构：先 **`createTransferDelivery`**（双侧发放，`type_enum` 仍为货位分配），再逐行源六元组 **`decreaseQuantity`**、目的六元组 **`increaseQuantity`** / **`createInventoryItem`**；**禁止**改变本库 Σ 数量 |
| **选品主表** | 库存批号行 + **ProductDefinition**；请求须带 **`purposeLocationId`**（= 分配药库）；须展示 **`lotNumber`**、**`locationStoreId`（源货位，只读）**、可用量 |
| **选品默认分配数量** | 选中库存行后，界面 **分配数量默认=该行源可用量**（按当前展示计量带，同盘点「实盘默认=账面」、出库选品默认可用量）；用户可改小；同意/保存仍校验 Σ ≤ 源可用量（**BR-WHS-LA-012**） |
| **初始化下拉** | **IF-WHS-LA-01** 返回**药库**位置列表（**OptionDto**），且仅含**下属存在启用 STORE 货位**的药库 + **管辖门控**；入库项目类型两档；**SupplyStatus**；人员策略同 **IF-WHS-SO-01** |
| **时间与操作者** | **`occurrence_time`** 制单时间（前端传）；**`apply_time`** 提交时写入；**`approval_time`** 同意/驳回时写入 |
| **枚举口径** | 凡 **`SupplyType` / `SupplyStatus`** 及库表枚举列，一律 **`getCode()`** 字符串 |
| **DM 路径** | 下文聚合路径均指 `docs/领域/DomainModel/` 下对应文件 |

### 1.4 本期范围与非目标

| 类别 | 内容 |
| --- | --- |
| **本期** | 药库货位分配列表、详情、新建、编辑、提交/撤回、同意/驳回、删除；init 仅「有启用货位」的药库；批号级选品；扁平行源/目的货位语义；同意货位间挪移 |
| **待评审对齐** | 侧栏货位筛 **OR** 语义与 **DD-库存货位 §6.4**（可选） |
| **非目标** | 跨药库调拨表达本场景；用 **`createTransfer`** 建调拨单；调入壳单；财务审批；批号维定价补录；追溯码全链路 |

### 1.5 领域清单（聚合 + 职责 + DM 路径）

| 聚合（域） | 在本场景中的职责（摘要） | DM 路径 |
| --- | --- | --- |
| **SupplyRequest（WKF）** | **`createLocationAllocation`** 建单/修订；审批；逻辑删除 | `DM-WKF-006-SupplyRequest-供应请求.md` |
| **SupplyDelivery（WKF）** | 同意路径 **`createTransferDelivery`**（双侧发放；单据类型仍为货位分配） | `DM-WKF-005-SupplyDelivery-供应发放.md` |
| **InventoryItem（WKF）** | 同意路径源减目增 / 新建目的行（六元组含货位） | `DM-WKF-008-InventoryItem-库存项.md` |
| **Location（ADM）** | 药库位置校验、货位 STORE 启用态、init 下拉 | `DM-ADM-003-Location-位置.md` |

### 1.6 业务规则（BR-*）

| 规则 ID | 描述（语义锚点） | 绑定 IF |
| --- | --- | --- |
| **BR-WHS-LA-001** | 最小建单必备字段；`type_enum` 须为 **`CABINET_LOCATION_ALLOCATION`** | IF-WHS-LA-04 |
| **BR-WHS-LA-002** | **`purpose_location_id`** 须为合法药库、∈ **IF-WHS-LA-01** 门控集合，且该库**已启用至少一货位** —— 对齐 **BR-SR-022** ① | IF-WHS-LA-04 / IF-WHS-LA-05 / IF-WHS-LA-11 |
| **BR-WHS-LA-003** | 同一 `bus_no` 状态一致 —— **BR-SR-002** | IF-WHS-LA-05～IF-WHS-LA-10 |
| **BR-WHS-LA-004** | 仅可编辑态修改 —— **BR-SR-003**、**BR-SR-014** | IF-WHS-LA-05 |
| **BR-WHS-LA-005** | 提交审批 —— **BR-SR-004** | IF-WHS-LA-06 |
| **BR-WHS-LA-006** | 同意/驳回追溯 —— **BR-SR-005** | IF-WHS-LA-08 / IF-WHS-LA-09 |
| **BR-WHS-LA-007** | 删除防下游引用 —— **BR-SR-010** | IF-WHS-LA-10 |
| **BR-WHS-LA-008** | 行：`source_location_id` = `purpose_location_id`；**源/目的货位不得相同**（含皆空）；`item_quantity` **>0**（拆零）；非空货位归属本库且启用 **STORE** —— **BR-SR-022** ②～④ | IF-WHS-LA-04 / IF-WHS-LA-05 |
| **BR-WHS-LA-009** | **源货位只读**：`source_location_store_id` 须与选库存事实一致，禁止篡改 | IF-WHS-LA-04 / IF-WHS-LA-05 / IF-WHS-LA-11 |
| **BR-WHS-LA-010** | **同意**路径：必落 **`createTransferDelivery`** + 逐行源减目增；本库 Σ 不变；同意前断言源可用量充足（含同单多行对同一源的累加占用）；**禁止**调入壳单、**禁止** `createTransfer` 建调拨单 —— **BR-SR-022** ⑤～⑦ | IF-WHS-LA-08 |
| **BR-WHS-LA-011** | 选品按 **`purposeLocationId`** 汇总库存；返回 **`locationStoreId` 只读** | IF-WHS-LA-11 |
| **BR-WHS-LA-012** | 同一源批可拆多行到多目的货位；各行 `item_quantity` 之和 ≤ 源可用量（同意前校验） | IF-WHS-LA-04 / IF-WHS-LA-08 |

---

## 2. 页面与接口总览（契约概览）

| IF 编号 | 用户动作 | 接口语义（业务） | 读/写 | 关键规则（BR） | 关键状态变化 | 涉及领域 | 查询服务 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| IF-WHS-LA-01 | 进入货位分配页面 | 初始化：**仅含启用货位的药库** **OptionDto**（`listAllActiveWarehouses` + **`hasActiveStoreUnder`** 过滤）；入库项目类型两档；**SupplyStatus**；人员下拉策略同药库出库 init | 读 | **BR-WHS-LA-002**（门控） | — | Location / SupplyStatus | **DM-ADM-003** §6.2.15 / **§6.2.16c** |
| IF-WHS-LA-02 | 查询/刷新列表 | 分页 **`CABINET_LOCATION_ALLOCATION`**；**`bus_no` 合并一行**；按 **`purpose_location_id`**、状态、日期、关键字筛选 | 读 | — | — | SupplyRequest | **`wkf_supply_request`** 列表 QueryService |
| IF-WHS-LA-03 | 查看详情 | 按 **`bus_no`** 加载头 + 批号级扁平行；回显源/目的货位、数量、批号、效期、单位 | 读 | **BR-WHS-LA-008** / **009** | — | SupplyRequest / ProductDefinition | 写模型一致口径 + 产品 QueryService |
| IF-WHS-LA-04 | 新建分配单 | **`createLocationAllocation`** 草稿；写入扁平行语义（**§1.3**）；**`PENDING_APPROVAL`** | 写 | BR-WHS-LA-001～002 / **008**～**009** / **012** | 新 **`bus_no`（`CLA`）**；待审核 | SupplyRequest / Location | 列表/详情刷新 |
| IF-WHS-LA-05 | 编辑分配单 | 可编辑态全量替换明细（软删旧行插新行） | 写 | BR-WHS-LA-004 / **008**～**009** | 明细变更 | SupplyRequest | 同上 |
| IF-WHS-LA-06 | 提交审批 | 待审核 → 审核中 | 写 | BR-WHS-LA-005 | `PENDING_APPROVAL` → `APPROVAL` | SupplyRequest | 待办、列表 |
| IF-WHS-LA-07 | 撤回审批 | 审核中撤回 | 写 | — | `APPROVAL` → `WITHDRAW` / `PENDING_APPROVAL`（以 **DM** 为准） | SupplyRequest | 同上 |
| IF-WHS-LA-08 | 审批同意 | **同意**；**`createTransferDelivery`** + 同库源货位减、目的货位增（总量不变） | 写 | BR-WHS-LA-006 / **010** / **012** | **`AGREE`**；发放 + 库存货位分布变更 | SupplyRequest → SupplyDelivery / InventoryItem | 列表/详情/库存 |
| IF-WHS-LA-09 | 审批驳回 | 驳回终态 | 写 | BR-WHS-LA-006 | `REJECT` | SupplyRequest | 同上 |
| IF-WHS-LA-10 | 删除单据 | 逻辑删除 | 写 | BR-WHS-LA-007 | 逻辑删除 | SupplyRequest | QueryService 隐藏 |
| IF-WHS-LA-11 | 选品检索 | 分页：本药库库存批号行 + **ProductDefinition**；**`purposeLocationId`** 必填；展示 **`lotNumber`**、**`locationStoreId` 只读**、可用量 | 读 | **BR-WHS-LA-011** | — | InventoryItem / ProductDefinition | 库存 + 产品 QueryService |

---

## 3. 缺口跟踪（Gap）

| Gap ID | 缺口类型 | 文件 + 章节 | 缺什么 / 不一致点 | 关闭条件 | 影响 IF | 优先级 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| — | — | — | **无待跟踪缺口**：**DM-WKF-006 §6.1.22** / **BR-SR-022** 已定义；**DM-ADM-003 v1.7** 已回写 **`hasActiveStoreUnder`** / **`listActiveStoresByParentLocationId`**（关闭原 Location 读侧文档漂移）；应用层未实现不算 Gap | — | — | — | — |

> **说明**：应用层未建由 **SDD → 应用层成码** 解决。

---

## 4. 接口编排说明书（业务步骤）

### IF-WHS-LA-01 进入货位分配页面初始化

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 用户进入药库货位分配菜单 |
| **主路径步骤** | **`listAllActiveWarehouses`** → 逐库 **`hasActiveStoreUnder`**（**DM-ADM-003 §6.2.16c**）过滤 → **`CurrentManagedLocationIdsResolver`** 管辖门控 → **OptionDto**；入库项目类型；**SupplyStatus**；人员经岗位收窄策略（同 **IF-WHS-SO-01**） |
| **关键分支** | **`hasActiveStoreUnder=false`** 的药库**不出现在**下拉 |
| **失败分支** | EX-WHS-LA-101 |
| **查询侧说明** | 无 |

### IF-WHS-LA-02 货位分配单列表查询

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 筛选、翻页、刷新 |
| **主路径步骤** | 固定 **`type_enum`=`CABINET_LOCATION_ALLOCATION`**；按 **`purpose_location_id`**、日期、状态、关键字筛选；**`bus_no` 聚合一行**；可选侧栏货位筛（**OR** 行级 `source_location_store_id` / `purpose_location_store_id`，见 **DD-库存货位 §6.4**） |
| **失败分支** | EX-WHS-LA-102 |
| **查询侧说明** | 列表展示 |

### IF-WHS-LA-03 货位分配单详情

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 从列表进入 |
| **主路径步骤** | **`getSupplyByBusNo`**；装配头（分配药库、状态、审批信息）与扁平行（源/目的货位名、数量、批号、效期、单位、备注） |
| **失败分支** | EX-WHS-LA-103 |
| **查询侧说明** | 详情展示 |

### IF-WHS-LA-04 新建货位分配单

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 已选分配药库（含启用货位） |
| **主路径步骤** | 调用 **`createLocationAllocation`**；每行写入 **§1.3** 字段；**`source_*` = `purpose_*`** 为本药库；初态 **待审核** |
| **关键分支** | 明细为空由产品/领域决定是否拒绝 |
| **失败分支** | EX-WHS-LA-001 / EX-WHS-LA-002 |
| **查询侧说明** | **`SupplyRequestCreatedEvent`** |

### IF-WHS-LA-05 编辑货位分配单

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 可编辑态 |
| **主路径步骤** | **`createLocationAllocation`** 首行带既有 **`busNo`**：领域 **`assertLocationAllocationLinesRevisable`** 后软删旧行并重插全量明细；字段语义同 **IF-WHS-LA-04** |
| **失败分支** | EX-WHS-LA-004 / EX-WHS-LA-105 |
| **查询侧说明** | **不**再发 **`SupplyRequestCreatedEvent`** |

### IF-WHS-LA-06～IF-WHS-LA-07、IF-WHS-LA-09～IF-WHS-LA-10

与 **AS-INV-WHS-003** **IF-WHS-SO-06 / 07 / 09 / 10** **同构**（提交、撤回、驳回、删除）；`type_enum` 门控为 **`CABINET_LOCATION_ALLOCATION`**。

### IF-WHS-LA-08 审批同意

| 维度 | 说明 |
| --- | --- |
| **触发前提** | **审核中**；防重复同意（**BR-SR-005** 类） |
| **主路径步骤** | ① 本单 **同意**（**`AGREE`**），记录审批人/时间。② **同一业务事务**内：同意前校验各源库存键累计分配量 ≤ 可用量。③ **`createTransferDelivery`**（双侧发放，与调拨同意发放同构；`type_enum` 仍为货位分配）。④ 遍历明细逐行：在**同一 `location_id`** 下，源六元组 **`decreaseQuantity`**；目的六元组 **`increaseQuantity`** / **`createInventoryItem`**。⑤ **禁止** `createTransfer` 建调拨单、**禁止**生成调入壳单、**不进**财务审批。⑥ 本库 Σ 数量不变 |
| **关键分支** | 任一步失败：对外未生效（**EX-WHS-LA-104**） |
| **查询侧说明** | 库存 QueryService、单据状态更新 |

### IF-WHS-LA-11 货位分配选品检索

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 新建/编辑打开选品；**`purposeLocationId`** ∈ **IF-WHS-LA-01** 药库集合 |
| **主路径步骤** | 分页查询本药库 **`InventoryItem`** 批号行；装配 **ProductDefinition**；每行带回 **`lotNumber`**、**`locationStoreId`（只读，可空=库房级）**、可用量/账面量、效期、**`unitBands`** |
| **前端回填** | 选中行后：**分配数量默认填入源可用量（展示带）**，源货位只读带回；目的货位不预填（空=回库房级）；避免选完忘记源侧有多少 |
| **失败分支** | EX-WHS-LA-102 |
| **查询侧说明** | 无 |

---

## 5. 业务异常与用户提示

| 语义代码 | 场景 | 用户提示方向 | 可重试 |
| --- | --- | --- | --- |
| EX-WHS-LA-001 | 建单校验失败 | 补全药库与明细、检查货位与数量 | 是 |
| EX-WHS-LA-002 | 分配药库非法或未启用货位 | 重新选择药库 | 是 |
| EX-WHS-LA-003 | 状态不允许 | 刷新后重试 | 是 |
| EX-WHS-LA-004 | 禁止编辑 | 说明单据状态 | 否 |
| EX-WHS-LA-005 | 删除被拒绝 | 状态或下游引用 | 否 |
| EX-WHS-LA-006 | 源/目的货位相同或货位非法 | 调整目的货位 | 是 |
| EX-WHS-LA-007 | 源可用量不足 | 减少数量或拆分其它批次 | 是 |
| EX-WHS-LA-101 | 主数据加载失败 | 稍后重试 | 是 |
| EX-WHS-LA-102 | 列表/选品失败 | 缩小条件 | 是 |
| EX-WHS-LA-103 | 详情不可用 | 返回列表 | 视情况 |
| EX-WHS-LA-104 | 同意货位挪移失败 | 联系管理员 | 视原因 |
| EX-WHS-LA-105 | 并发冲突 | 刷新后重试 | 是 |

---

## 6. 事件语义与消费方

| 事件（以 **DM-WKF-006** §5 为准） | 触发相位 | 典型消费方 |
| --- | --- | --- |
| `SupplyRequestCreatedEvent` | IF-WHS-LA-04 | QueryService 列表查询 |
| `SupplyRequestSubmittedEvent` | IF-WHS-LA-06 | 待办 |
| `SupplyRequestWithdrawnEvent` | IF-WHS-LA-07 | 列表 |
| `SupplyRequestAgreedEvent` | IF-WHS-LA-08 | 列表；触发发放 + 库存货位编排 |
| `SupplyRequestRejectedEvent` | IF-WHS-LA-09 | 列表 |
| `SupplyRequestDeletedEvent` | IF-WHS-LA-10 | QueryService 隐藏 |
| `SupplyDeliveryCreatedEvent` | IF-WHS-LA-08（**`createTransferDelivery`**） | 发放事实可查 |
| Inventory 侧事件 | IF-WHS-LA-08 下游 | 库存 QueryService |

---

## 7. 非功能性需求

| 类别 | 要求 |
| --- | --- |
| **性能** | 批号级选品分页可接受；大批量同意可分批落库（**SDD** 定） |
| **幂等** | 同意/提交重复请求幂等 |
| **并发** | 同单乐观锁 |
| **一致性** | **同意**与货位库存变更对外一致；本库总量不变 |
| **审计** | 审批人、分配药库、批号、源/目的货位、数量可追溯 |

---

## 8. 测试要点（业务视角）

| 类别 | 要点 |
| --- | --- |
| **正向** | 选有货位药库 → 选品（源货位只读，**分配数量默认=源可用量**）→ 可改目的货位/改小数量 → 保存 → 提交 → 同意 → 源减、目的增、总量不变 |
| **默认数量** | 选品后分配数量预填为源可用量（展示带）；用户改小后保存成功；改大超过可用量拒绝 |
| **上架/下架** | 库房级（空源货位）→ 某货位；某货位 → 库房级（空目的货位） |
| **拆分** | 同一源批两行不同目的货位；同意前两行数量之和 ≤ 源可用量 |
| **init** | 无启用货位的药库不出现在下拉 |
| **源货位只读** | 保存后源货位与选品一致，不可被手改 |
| **负向** | 源=目的货位拒绝；跨库拒绝；源量不足拒绝；未启用货位库拒绝开单 |
| **规则** | 非法药库拒绝；重复同意防重 |

---

## 9. 关联文档与变更历史

### 9.1 关联文档

| 文档编码 / 路径（纯文本，非互链前提） |
| --- |
| `DM-WKF-006-SupplyRequest-供应请求.md`（§6.1.22 · **BR-SR-022**） |
| `DM-WKF-005-SupplyDelivery-供应发放.md`（§6.1.2 **`createTransferDelivery`**） |
| `DM-WKF-008-InventoryItem-库存项.md`（§3 供应侧货位编排） |
| `DM-ADM-003-Location-位置.md` |
| `DD-库存货位-主数据与自适应落库.md`（§6.5） |
| `AS-INV-PHA-012-药房货位分配单.md`（对偶页） |
| `AS-INV-DEP-015-科室货位分配单.md`（对偶页） |
| `docs/应用/zxplat-application/AppService-SDD/AS-INV-WHS-016-药库货位分配单-SDD.md` |

### 9.2 变更历史

| 版本 | 日期 | 变更摘要 |
| --- | --- | --- |
| v2026.11.19-loc | 2026-11-19 | **货位对齐 DD-库存货位 v1.21/v1.22**：①写路径明细行 `source/purposeLocationStoreId` 优先落库（单头仅兼容回落；退领/退库禁只写单头丢 id）；②盘点/损益/领用/退领等 purpose 空←source 镜像，写门禁检**有效货位**；③展示有货位才显名、空货位空着，**禁止「库房级」占位**；④明细列顺序货位→备注→操作；⑤详情 enrich `*LocationStoreName` 空 id 写空串 |
| v0.4 | 2026-11-19 | **代码先行回写**：§1.3 / IF-WHS-LA-11 / §8 — 选品后**分配数量默认=源可用量（展示带）**，对齐盘点实盘默认账面 |
| v0.3 | 2026-11-19 | IF-01 / Gap：对齐 **DM-ADM-003 v1.7** **`hasActiveStoreUnder`**（关闭 Location 读侧漂移） |
| v0.2 | 2026-11-19 | **同意必落 `createTransferDelivery`** + 库存源减目增（与其它执行单据同构）；仍禁止调入壳单 / `createTransfer` 建单 |
| v0.1 | 2026-11-19 | 初稿：**`CABINET_LOCATION_ALLOCATION`**；单药库 purpose；扁平行源/目的货位；文档先行 |

### 9.3 IF→DM 追溯摘要

| IF | 业务语义锚点 |
| --- | --- |
| IF-WHS-LA-01 | **DM-ADM-003** Location（药库 + STORE 货位） |
| IF-WHS-LA-02～03 | **DM-WKF-006** SupplyRequest QueryService |
| IF-WHS-LA-04 / 05 | **DM-WKF-006** **`createLocationAllocation` §6.1.22** |
| IF-WHS-LA-08 | **DM-WKF-005** **`createTransferDelivery`** + **DM-WKF-008** 源减目增 / `createInventoryItem` |
| IF-WHS-LA-11 | **DM-WKF-008** 批号库存查询（含 `location_store_id`） |

---

**文档负责人**：（待填） · **评审**：（待填）