# 药房货位分配单 · 应用服务设计（AS）

> **文档职责**：说明「药房货位分配单」页面的**接口契约（IF）**、业务语义、涉及聚合与 QueryService、规则（BR）、编排意图；作为上游契约供详细设计与实现对齐。
>
> **本文必须写**：IF 编号；用户动作与读写属性；关键校验与状态变化；Gap；异常口径；事件语义；非功能约束；业务向测试要点。
>
> **本文禁止写**：具体类名/应用方法名；Request/Response 字段明细；包路径；Mapper；伪代码；写库顺序；QueryService 字段组装规则。
>
> **页面边界**：药房业务线 — 药房人员维护 **`PHARMACY_LOCATION_ALLOCATION`**（与 **`SupplyType#getCode()`** 一致）货位整理申请与审批闭环。**执行单据（免申请）**：审批**同意**后编排 **`createTransferDelivery`** + **`InventoryItem` 源货位减、目的货位增**；**本库房 Σ 库存量不变**。`source_location_id` = `purpose_location_id` = 本药房；**禁止**跨库房、调入壳单、`createTransfer` 建调拨单、财务审批。
>
> **与药库货位分配对偶**：与 **AS-INV-WHS-016-药库货位分配单** **同构**；差异仅为 **`type_enum`**、**init 仅药房列表（含启用货位过滤）**、**`bus_no` 前缀 `PLA`**、异常码前缀 **`EX-PHA-LA-*`**。扁平行、选品、同意编排语义与 **AS-INV-WHS-016 §1.3** **完全一致**。
>
> **覆盖声明**：本稿以 **AS-INV-WHS-016** 与 **DM-WKF-006 §6.1.22** 为基线。
>
> **编码**：AS-INV-PHA-012 · **版本**：v0.1 · **日期**：2026-11-19

---

## 1. 场景概述

### 1.1 目标与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | 创建 **`PHARMACY_LOCATION_ALLOCATION`** 草稿；扁平行维护；审批闭环；**同意**后同药房内货位挪移 |
| **在外** | 药库 **`CABINET_LOCATION_ALLOCATION`**（**AS-INV-WHS-016**）；科室 **`DEPT_LOCATION_ALLOCATION`**（**AS-INV-DEP-015**）；调拨；财务审批 |
| **涉及域** | 写侧：**SupplyRequest**、**SupplyDelivery**、**InventoryItem**；主数据：**Location**（**`LocationForm.PHARMACY`** + STORE 货位）；读侧：**SupplyRequest**、**InventoryItem**、**ProductDefinition** |
| **跨域** | **AGREE** 后 **`createTransferDelivery`** + **InventoryItem** 同库不同货位增减 |
| **编排权威** | 以本文 **§2、§4** 为准；行字段与 **AS-INV-WHS-016 §1.3** 一致 |

### 1.2 角色与关键动作

| 角色 | 关键动作 |
| --- | --- |
| **药房制单员** | 列表 → 选药房（有启用货位）→ 选品 → 填目的货位与数量 → 保存 → 提交 →（必要时）撤回 |
| **药房主管/审批人** | 同意 / 驳回 |
| **管理员** | 待审核态修改或删除 |

### 1.3 术语与口径约定

| 术语 | 口径 |
| --- | --- |
| **药房货位分配单** | `type_enum`=`**PHARMACY_LOCATION_ALLOCATION**` |
| **`bus_no` 前缀** | **`PLA`**（**`SupplyType.busNoSeqKey`**） |
| **分配库房** | **`purpose_location_id`** = 本药房；形态 **`LocationForm.PHARMACY`** |
| **行字段 / 同意 / 选品** | 同 **AS-INV-WHS-016 §1.3** |
| **init** | **IF-PHA-LA-01** **仅**药房 **OptionDto**（**`listAllActivePharmacies`** + **启用 STORE 货位子过滤** + 管辖门控）；**不**返回药库列表 |
| **互指** | 药库货位分配全文见 **AS-INV-WHS-016**；本节仅列药房差异项 |

### 1.4 本期范围与非目标

| 类别 | 内容 |
| --- | --- |
| **本期** | 药房货位分配全生命周期 + 单药房 init + 扁平行 + 同意货位挪移 |
| **非目标** | 药库/科室货位分配；调拨壳单；财务审批 |

### 1.5 领域清单（聚合 + 职责 + DM 路径）

与 **AS-INV-WHS-016 §1.5** 相同（**`createLocationAllocation`** / **`createTransferDelivery`** / **InventoryItem** / **Location**）。

### 1.6 业务规则（BR-*）

| 规则 ID | 描述 | 绑定 IF |
| --- | --- | --- |
| **BR-PHA-LA-001** | `type_enum` = **`PHARMACY_LOCATION_ALLOCATION`** | IF-PHA-LA-04 |
| **BR-PHA-LA-002** | **`purpose_location_id`** 须为合法药房且 ∈ **IF-PHA-LA-01**；须已启用至少一货位（**BR-SR-022**） | IF-PHA-LA-04 / 05 / 11 |
| **BR-PHA-LA-003** | 同单状态一致 **BR-SR-002** | IF-PHA-LA-05～10 |
| **BR-PHA-LA-004** | 可编辑态 **BR-SR-003** | IF-PHA-LA-05 |
| **BR-PHA-LA-005** | 提交 **BR-SR-004** | IF-PHA-LA-06 |
| **BR-PHA-LA-006** | 同意/驳回 **BR-SR-005** | IF-PHA-LA-08 / 09 |
| **BR-PHA-LA-007** | 删除 **BR-SR-010** | IF-PHA-LA-10 |
| **BR-PHA-LA-008** | 行货位与数量规则同 **BR-WHS-LA-008** / **009** / **012**（**BR-SR-022**） | IF-PHA-LA-04 / 05 / 08 |
| **BR-PHA-LA-009** | **同意**必落 **`createTransferDelivery`** + 同库源减目增；无调入壳单；非财务审批（**BR-WHS-LA-010** 同等） | IF-PHA-LA-08 |
| **BR-PHA-LA-010** | 选品按 **`purposeLocationId`**；**`locationStoreId` 只读** | IF-PHA-LA-11 |

---

## 2. 页面与接口总览（契约概览）

| IF 编号 | 用户动作 | 接口语义 | 读/写 | 关键规则 | 关键状态变化 | 涉及领域 | 查询服务 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| IF-PHA-LA-01 | 进入页面 | init：**仅含启用货位的药房** + 项目类型 + **SupplyStatus** + 人员策略 | 读 | BR-PHA-LA-002 | — | Location | — |
| IF-PHA-LA-02 | 列表 | 分页 **`PHARMACY_LOCATION_ALLOCATION`**，按 **`purpose_location_id`** 筛选 | 读 | — | — | SupplyRequest | **`wkf_supply_request`** |
| IF-PHA-LA-03 | 详情 | 扁平行 + 源/目的货位回显 | 读 | BR-PHA-LA-008 | — | SupplyRequest / ProductDefinition | 写模型 + QueryService |
| IF-PHA-LA-04 | 新建 | **`createLocationAllocation`**，`type_enum`=`PHARMACY_LOCATION_ALLOCATION` | 写 | BR-PHA-LA-001～002 / 008 | 新 **`bus_no`（`PLA`）** | SupplyRequest | 刷新 |
| IF-PHA-LA-05 | 编辑 | 可编辑态改明细 | 写 | BR-PHA-LA-004 / 008 | 明细变更 | SupplyRequest | 同上 |
| IF-PHA-LA-06 | 提交 | 待审核 → 审核中 | 写 | BR-PHA-LA-005 | → `APPROVAL` | SupplyRequest | 待办 |
| IF-PHA-LA-07 | 撤回 | 审核中撤回 | 写 | — | 撤回态 | SupplyRequest | 同上 |
| IF-PHA-LA-08 | 同意 | **`createTransferDelivery`** + 源减目增 | 写 | BR-PHA-LA-006 / 009 | `AGREE` | SupplyRequest → SupplyDelivery / InventoryItem | 库存 |
| IF-PHA-LA-09 | 驳回 | 驳回 | 写 | BR-PHA-LA-006 | `REJECT` | SupplyRequest | 同上 |
| IF-PHA-LA-10 | 删除 | 逻辑删除 | 写 | BR-PHA-LA-007 | 删 | SupplyRequest | 隐藏 |
| IF-PHA-LA-11 | 选品 | 库存批号行 + **`purposeLocationId`**；**`lotNumber`**、**`locationStoreId` 只读** | 读 | BR-PHA-LA-010 | — | InventoryItem / ProductDefinition | 库存 + 产品 |

---

## 3. 缺口跟踪（Gap）

| Gap ID | 缺口类型 | 文件 + 章节 | 缺什么 / 不一致点 | 关闭条件 | 影响 IF | 优先级 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| — | — | — | **无待跟踪缺口**（**DM-WKF-006 §6.1.22**；**DM-ADM-003 v1.7** **`hasActiveStoreUnder`** 已回写；应用层未实现不算 Gap） | — | — | — | — |

---

## 4. 接口编排说明书（业务步骤）

除 **`type_enum`**、**init 仅药房（`listAllActivePharmacies` + 启用货位过滤）**、异常码前缀 **`EX-PHA-LA-*`** 外，各 IF 编排与 **AS-INV-WHS-016 §4** **同构**。下列仅列药房差异摘要：

| IF | 药房差异要点 |
| --- | --- |
| **IF-PHA-LA-01** | **`pharmacyLocationOptions`**；门控策略同 **IF-PHA-IN-01** 药房侧 |
| **IF-PHA-LA-02** | 固定 **`PHARMACY_LOCATION_ALLOCATION`**；列表展示「分配药房」 |
| **IF-PHA-LA-04** | **`createLocationAllocation`** 行 **`type_enum`** 必须为 **`PHARMACY_LOCATION_ALLOCATION`** |
| **IF-PHA-LA-08** | 库存在 **分配药房** `purpose_location_id` 上按行源减目增；**禁止**调入壳单 |
| **IF-PHA-LA-11** | **`purposeLocationId`** = 当前分配药房 |

**IF-PHA-LA-06～07、09～10**：同 **AS-INV-WHS-016** 对应 IF。

**IF-PHA-LA-08 审批同意（完整语义）**：① 单 **同意**。② 校验源累计量。③ **`createTransferDelivery`**。④ 逐行源减目增 / 目的无行则新建。⑤ 本药房总量不变。⑥ 失败则 **EX-PHA-LA-104**。

---

## 5. 业务异常与用户提示

| 语义代码 | 场景 | 用户提示方向 | 可重试 |
| --- | --- | --- | --- |
| EX-PHA-LA-001 | 建单失败 | 补全明细 | 是 |
| EX-PHA-LA-002 | 药房非法或未启用货位 | 重选药房 | 是 |
| EX-PHA-LA-003 | 状态不允许 | 刷新 | 是 |
| EX-PHA-LA-004 | 禁止编辑 | 说明状态 | 否 |
| EX-PHA-LA-005 | 删除拒绝 | 说明原因 | 否 |
| EX-PHA-LA-006 | 货位非法或源=目的 | 调整货位 | 是 |
| EX-PHA-LA-007 | 源量不足 | 减量 | 是 |
| EX-PHA-LA-101 | init 失败 | 稍后重试 | 是 |
| EX-PHA-LA-102 | 查询失败 | 缩小条件 | 是 |
| EX-PHA-LA-103 | 详情不可用 | 返回列表 | 视情况 |
| EX-PHA-LA-104 | 同意失败 | 联系管理员 | 视原因 |
| EX-PHA-LA-105 | 并发冲突 | 刷新 | 是 |

---

## 6. 事件语义与消费方

与 **AS-INV-WHS-016 §6** 相同（**`SupplyRequest*Event`** + 同意相位库存货位副作用）。

---

## 7. 非功能性需求

与 **AS-INV-WHS-016 §7** 相同。

---

## 8. 测试要点（业务视角）

| 类别 | 要点 |
| --- | --- |
| **对偶** | 与 **AS-INV-WHS-016** 测试矩阵相同，仅 **`type_enum`** 与 **init 药房列表** 不同 |
| **药房门控** | 非药房位置拒绝建单/选品 |
| **货位挪移** | 同意后药房总量不变，仅货位分布变化 |

---

## 9. 关联文档与变更历史

### 9.1 关联文档

| 文档 |
| --- |
| `DM-WKF-006-SupplyRequest-供应请求.md` |
| `DM-WKF-008-InventoryItem-库存项.md` |
| `DD-库存货位-主数据与自适应落库.md`（§6.5） |
| `AS-INV-WHS-016-药库货位分配单.md` |
| `docs/应用/zxplat-application/AppService-SDD/AS-INV-PHA-012-药房货位分配单-SDD.md` |

### 9.2 变更历史

| 版本 | 日期 | 变更摘要 |
| --- | --- | --- |
| v2026.11.19-loc | 2026-11-19 | **货位对齐 DD-库存货位 v1.21/v1.22**：①写路径明细行 `source/purposeLocationStoreId` 优先落库（单头仅兼容回落；退领/退库禁只写单头丢 id）；②盘点/损益/领用/退领等 purpose 空←source 镜像，写门禁检**有效货位**；③展示有货位才显名、空货位空着，**禁止「库房级」占位**；④明细列顺序货位→备注→操作；⑤详情 enrich `*LocationStoreName` 空 id 写空串 |
| v0.2 | 2026-11-19 | 跟随 **AS-INV-WHS-016 v0.4**：选品后分配数量默认=源可用量（展示带），见药库 AS §1.3 |
| v0.1 | 2026-11-19 | 初稿：药房对偶 **AS-INV-WHS-016**；**`PLA`** |

---

**文档负责人**：（待填） · **评审**：（待填）