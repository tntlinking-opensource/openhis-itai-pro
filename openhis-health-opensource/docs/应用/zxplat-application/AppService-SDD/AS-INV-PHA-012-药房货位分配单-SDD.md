# 药房货位分配单 · 应用服务详细设计（SDD）

> 编码：AS-INV-PHA-012-SDD  
> 版本：v0.1 | 日期：2026-11-19 | 作者：（待填）

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| 模块 | 药房货位分配单（**`PHARMACY_LOCATION_ALLOCATION`** · **`SupplyType#PHARMACY_LOCATION_ALLOCATION`**） |
| 边界 | 与 **AS-INV-WHS-016-SDD** 同构；差异：**`PLA`**、**init 仅药房**、**HTTP 前缀 `inventoryPharmacyLocationAllocation`**、**`LocationForm.PHARMACY`** |
| 编排权威 | `AS-INV-PHA-012-药房货位分配单.md`（**v0.1**）§2、§4 |
| 方法权威 | `DM-WKF-006` §6.1.22 **`createLocationAllocation`**；`DM-WKF-008` 货位增减 |
| 严格对齐 | IF **IF-PHA-LA-01～11** |
| 交叉引用 | 字段口径、同意 **WHS-LA-SDD-R-001** 同等、修订 **WHS-LA-SDD-R-002**、init 货位过滤 — 以 **`AS-INV-WHS-016-药库货位分配单-SDD.md`** 为母版；本文仅写药房差异 |

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| **`bus_no`** | 序号键 **`PLA`** |
| 分配库房 | **`purposeLocationId`**（药房） |
| 同意库存 | **PHA-LA-SDD-R-001** = **WHS-LA-SDD-R-001**（**`createTransferDelivery`** + 同 `location_id` 不同 store） |

### 1.3 实现裁决

| 裁决 ID | 内容 |
| --- | --- |
| **PHA-LA-SDD-R-001** | 同 **WHS-LA-SDD-R-001** |
| **PHA-LA-SDD-R-002** | 同 **WHS-LA-SDD-R-002**（**`createLocationAllocation`** 修订） |
| **PHA-LA-SDD-R-003～006** | 同 **WHS-LA-SDD-R-003～006** |

## 2. 代码结构

```text
com/openhis/health/application/inventory/pharmacy/locationallocation/
  service/InventoryPharmacyLocationAllocationAppService.java
  request/   LoadPharmacyLocationAllocationFormInitRequest …
  response/
  dto/       PharmacyLocationAllocationListRowDto、PharmacyLocationAllocationLineDto …
  mapper/    InventoryPharmacyLocationAllocationMapper / MapperImpl
```

### 2.1 依赖注入

与 **AS-INV-WHS-016-SDD §2.1** 一致；**`LocationQueryService#listAllActivePharmacies`** 替代 **`listAllActiveWarehouses`**；其余 **`SupplyRequest` / `InventoryItem`** 不变。

### 2.2 领域方法白名单

| 类型 | 方法 | 用于 IF |
| --- | --- | --- |
| `LocationQueryService` | **`listAllActivePharmacies`**（+ 启用货位过滤） | IF-PHA-LA-01、02、04、05、11 |
| 其余 | 同 **WHS-016 §2.2** | IF-PHA-LA-02～11 |

### 2.3 枚举

| 类别 | 说明 |
| --- | --- |
| 单据类型 | **`PHARMACY_LOCATION_ALLOCATION`**（type **36**） |
| 序号键 | **`PLA`** |

## 3. 应用服务接口

**HTTP**：**`POST /api/app/inventoryPharmacyLocationAllocation/{methodName}`**

| IF | 方法 | HTTP 路径后缀 |
| --- | --- | --- |
| IF-PHA-LA-01 | `loadPharmacyLocationAllocationFormInit` | `…/loadPharmacyLocationAllocationFormInit` |
| IF-PHA-LA-02 | `pagePharmacyLocationAllocations` | `…/pagePharmacyLocationAllocations` |
| IF-PHA-LA-03 | `getPharmacyLocationAllocationDetail` | `…/getPharmacyLocationAllocationDetail` |
| IF-PHA-LA-04 | `createPharmacyLocationAllocation` | `…/createPharmacyLocationAllocation` |
| IF-PHA-LA-05 | `updatePharmacyLocationAllocation` | `…/updatePharmacyLocationAllocation` |
| IF-PHA-LA-06 | `submitPharmacyLocationAllocationApproval` | `…/submitPharmacyLocationAllocationApproval` |
| IF-PHA-LA-07 | `withdrawPharmacyLocationAllocationApproval` | `…/withdrawPharmacyLocationAllocationApproval` |
| IF-PHA-LA-08 | `agreePharmacyLocationAllocation` | `…/agreePharmacyLocationAllocation` |
| IF-PHA-LA-09 | `rejectPharmacyLocationAllocation` | `…/rejectPharmacyLocationAllocation` |
| IF-PHA-LA-10 | `removePharmacyLocationAllocation` | `…/removePharmacyLocationAllocation` |
| IF-PHA-LA-11 | `pageProductsForPharmacyLocationAllocation` | `…/pageProductsForPharmacyLocationAllocation` |

### 3.1 药房差异要点（相对 WHS-LA）

| 项 | 药房 |
| --- | --- |
| init | **`pharmacyLocationOptions`**：**`listAllActivePharmacies`** + 货位启用过滤 + Gate |
| 建单 Cmd | **`CreateLocationAllocationCommand`** 行 **`typeEnum=PHARMACY_LOCATION_ALLOCATION`** |
| IF-PHA-LA-08 | **`agreePharmacyLocationAllocation`**；**PHA-LA-SDD-R-001** |
| 失败码前缀 | **`PHA_LA_*`**（映射 **EX-PHA-LA-***） |

Request/DTO 命名：**`PharmacyLocationAllocation*`**；行字段与 **`LocationAllocationLineDto`** 同构。

## 4. QueryService 与事件刷新

同 **WHS-016-SDD §4**；列表过滤 **`PHARMACY_LOCATION_ALLOCATION`**。

## 5. 写库顺序

同 **WHS-016-SDD §5**；**IF-PHA-LA-08**：**`agreeRequest` → `flush` → `createTransferDelivery` → 库存源减目增**。

## 6. 非功能性需求

同 **WHS-016-SDD §6**。

## 7. 测试要点

同 **WHS-016-SDD §7**；附加药房门控。

## 8. 变更历史

| 版本 | 日期 | 变更摘要 |
| --- | --- | --- |
| v2026.11.19-loc | 2026-11-19 | **货位对齐 DD-库存货位 v1.21/v1.22**：①写路径明细行 `source/purposeLocationStoreId` 优先落库（单头仅兼容回落；退领/退库禁只写单头丢 id）；②盘点/损益/领用/退领等 purpose 空←source 镜像，写门禁检**有效货位**；③展示有货位才显名、空货位空着，**禁止「库房级」占位**；④明细列顺序货位→备注→操作；⑤详情 enrich `*LocationStoreName` 空 id 写空串 |
| v0.2 | 2026-11-19 | 同意对齐母版：**`createTransferDelivery`** + 库存挪移 |
| v0.1 | 2026-11-19 | 初稿：药房对偶 **WHS-016-SDD** |

---

**文档负责人**：（待填）