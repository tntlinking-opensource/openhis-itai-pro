# 科室货位分配单 · 应用服务设计（AS）

> **文档职责**：说明「科室药房货位分配单」页面的**接口契约（IF）**、业务语义、涉及聚合与 QueryService、规则（BR）、编排意图；作为上游契约供详细设计与实现对齐。
>
> **页面边界**：科室药房业务线 — **`DEPT_LOCATION_ALLOCATION`** 货位整理；库位须为 **`LocationForm#DEPARTMENT_PHARMACY`**；同意后 **`createTransferDelivery`** + 同科室药房内源货位减、目的货位增；**总量不变**；**不经**财务审批；**无**调入壳单。
>
> **与药库/药房对偶**：与 **AS-INV-WHS-016** **同构**；差异为 **`type_enum`**、**init 仅科室药房（`listAllActiveDepartmentPharmacies` + 启用货位过滤）**、**经手人下拉为全体在职医务人员（同 AS-INV-DEP-005 损益）**、**`bus_no` 前缀 `DLA`**、**`EX-DEP-LA-*`**。
>
> **编码**：AS-INV-DEP-015 · **版本**：v0.1 · **日期**：2026-11-19

---

## 1. 场景概述

### 1.1 目标与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | **`DEPT_LOCATION_ALLOCATION`** 草稿、扁平行、审批、同意货位挪移 |
| **在外** | 药库/药房货位分配；调拨；财务审批 |
| **涉及域** | **SupplyRequest**、**SupplyDelivery**、**InventoryItem**、**Location**（**`DEPARTMENT_PHARMACY`** + STORE） |
| **编排权威** | 本文 **§2、§4**；行语义同 **AS-INV-WHS-016 §1.3** |

### 1.2 角色与关键动作

| 角色 | 关键动作 |
| --- | --- |
| **科室药房制单员** | 列表 → 选科室药房（有货位）→ 选品 → 填目的货位 → 保存 → 提交 |
| **审批人** | 同意 / 驳回 |
| **管理员** | 待审核改单/删单 |

### 1.3 术语与口径约定

| 术语 | 口径 |
| --- | --- |
| **科室货位分配单** | `type_enum`=`**DEPT_LOCATION_ALLOCATION**` |
| **`bus_no` 前缀** | **`DLA`** |
| **分配库房** | **`purpose_location_id`**；形态 **`LocationForm.DEPARTMENT_PHARMACY`** |
| **行字段 / 同意** | 同 **AS-INV-WHS-016 §1.3** |
| **init** | **IF-DEP-LA-01**：**`listAllActiveDepartmentPharmacies`** + 启用 STORE 过滤 + 管辖 Gate；经手人 **`listAllActivePractitionersForInventoryDocHandlerSelect`**（全体在职 + 拼音，同 **AS-INV-DEP-005**） |

### 1.4 本期范围与非目标

| 类别 | 内容 |
| --- | --- |
| **本期** | 科室货位分配全生命周期 |
| **非目标** | 药库/药房侧；财务审批；调拨壳单 |

### 1.5 领域清单

同 **AS-INV-WHS-016 §1.5**。

### 1.6 业务规则（BR-*）

| 规则 ID | 描述 | 绑定 IF |
| --- | --- | --- |
| **BR-DEP-LA-001** | `type_enum` = **`DEPT_LOCATION_ALLOCATION`** | IF-DEP-LA-04 |
| **BR-DEP-LA-002** | **`purpose_location_id`** ∈ **IF-DEP-LA-01**；**`DEPARTMENT_PHARMACY`**；已启用货位（**BR-SR-022**） | IF-DEP-LA-04 / 05 / 11 |
| **BR-DEP-LA-003～007** | 同 **BR-PHA-LA-003～007** 语义 | IF-DEP-LA-05～10 |
| **BR-DEP-LA-008** | 行货位规则同 **BR-WHS-LA-008**～**012** | IF-DEP-LA-04 / 05 / 08 |
| **BR-DEP-LA-009** | 同意 **`createTransferDelivery`** + 货位挪移；非财务；无调入壳单 | IF-DEP-LA-08 |
| **BR-DEP-LA-010** | 选品 **`locationStoreId` 只读** | IF-DEP-LA-11 |

---

## 2. 页面与接口总览（契约概览）

| IF 编号 | 用户动作 | 接口语义 | 读/写 | 关键规则 | 涉及领域 |
| --- | --- | --- | --- | --- | --- |
| IF-DEP-LA-01 | 进入页面 | init：科室药房（有货位）+ 项目类型 + SupplyStatus + **经手人（全体在职）** | 读 | BR-DEP-LA-002 | Location |
| IF-DEP-LA-02 | 列表 | 分页 **`DEPT_LOCATION_ALLOCATION`** | 读 | — | SupplyRequest |
| IF-DEP-LA-03 | 详情 | 扁平行详情 | 读 | BR-DEP-LA-008 | SupplyRequest |
| IF-DEP-LA-04 | 新建 | **`createLocationAllocation`** | 写 | BR-DEP-LA-001～002 / 008 | SupplyRequest |
| IF-DEP-LA-05 | 编辑 | 可编辑态改单 | 写 | BR-DEP-LA-004 / 008 | SupplyRequest |
| IF-DEP-LA-06 | 提交 | 提交审批 | 写 | BR-DEP-LA-005 | SupplyRequest |
| IF-DEP-LA-07 | 撤回 | 撤回 | 写 | — | SupplyRequest |
| IF-DEP-LA-08 | 同意 | **`createTransferDelivery`** + 源减目增 | 写 | BR-DEP-LA-006 / 009 | SupplyRequest / SupplyDelivery / InventoryItem |
| IF-DEP-LA-09 | 驳回 | 驳回 | 写 | BR-DEP-LA-006 | SupplyRequest |
| IF-DEP-LA-10 | 删除 | 逻辑删除 | 写 | BR-DEP-LA-007 | SupplyRequest |
| IF-DEP-LA-11 | 选品 | 批号行 + **`locationStoreId` 只读** | 读 | BR-DEP-LA-010 | InventoryItem |

---

## 3. 缺口跟踪（Gap）

| Gap ID | 缺口类型 | 描述 | 状态 |
| --- | --- | --- | --- |
| — | — | **无待跟踪缺口**（**DM-WKF-006 §6.1.22**；**DM-ADM-003 v1.7** **`hasActiveStoreUnder`** 已回写；应用层未实现不算 Gap） | — |

---

## 4. 接口编排说明书（业务步骤）

除 **init 科室药房 + 经手人全体在职**、**`DEPT_LOCATION_ALLOCATION`**、**`EX-DEP-LA-*`** 外，与 **AS-INV-WHS-016 §4** 同构。

| IF | 科室差异要点 |
| --- | --- |
| **IF-DEP-LA-01** | **`listAllActiveDepartmentPharmacies`**；经手人同 **AS-INV-DEP-005 IF-DEP-GL-01** |
| **IF-DEP-LA-02** | 列表 **`purposeLocationId`** 筛选；形态 **`DEPARTMENT_PHARMACY`** |
| **IF-DEP-LA-08** | 同库货位挪移；**非**财务审批 |

---

## 5. 业务异常与用户提示

| 语义代码 | 场景 |
| --- | --- |
| EX-DEP-LA-001 | 建单校验失败 |
| EX-DEP-LA-002 | 科室药房非法或未启用货位 |
| EX-DEP-LA-003 | 状态不允许 |
| EX-DEP-LA-004 | 禁止编辑 |
| EX-DEP-LA-005 | 删除拒绝 |
| EX-DEP-LA-006 | 货位非法 |
| EX-DEP-LA-007 | 源量不足 |
| EX-DEP-LA-101～105 | 同 **EX-PHA-LA-101～105** 语义 |

---

## 6. 事件语义与消费方

同 **AS-INV-WHS-016 §6**。

---

## 7. 非功能性需求

同 **AS-INV-WHS-016 §7**。

---

## 8. 测试要点（业务视角）

| 类别 | 要点 |
| --- | --- |
| **对偶** | 与 **AS-INV-WHS-016** 同矩阵；init 为科室药房 + 全体经手人 |
| **形态** | 非 **`DEPARTMENT_PHARMACY`** 拒绝 |

---

## 9. 关联文档与变更历史

### 9.1 关联文档

`DM-WKF-006` · `DM-WKF-008` · `DD-库存货位` §6.5 · `AS-INV-WHS-016` · `AS-INV-DEP-005` · `AS-INV-DEP-015` 对应 SDD 路径

### 9.2 变更历史

| 版本 | 日期 | 变更摘要 |
| --- | --- | --- |
| v2026.11.19-loc | 2026-11-19 | **货位对齐 DD-库存货位 v1.21/v1.22**：①写路径明细行 `source/purposeLocationStoreId` 优先落库（单头仅兼容回落；退领/退库禁只写单头丢 id）；②盘点/损益/领用/退领等 purpose 空←source 镜像，写门禁检**有效货位**；③展示有货位才显名、空货位空着，**禁止「库房级」占位**；④明细列顺序货位→备注→操作；⑤详情 enrich `*LocationStoreName` 空 id 写空串 |
| v0.2 | 2026-11-19 | 跟随 **AS-INV-WHS-016 v0.4**：选品后分配数量默认=源可用量（展示带），见药库 AS §1.3 |
| v0.1 | 2026-11-19 | 初稿：**`DLA`** · 科室药房对偶 |

---

**文档负责人**：（待填） · **评审**：（待填）