# 科室货位分配单 · 应用服务详细设计（SDD）

> 编码：AS-INV-DEP-015-SDD  
> 版本：v0.1 | 日期：2026-11-19

## 1. 实现边界

| 项 | 内容 |
| --- | --- |
| 模块 | 科室药房货位分配单（**`DEPT_LOCATION_ALLOCATION`**，`SupplyType#DEPT_LOCATION_ALLOCATION`） |
| 边界 | 与 **AS-INV-WHS-016-SDD** 同构；差异：**科室药房位置门控**、**HTTP 前缀 `inventoryDepartmentLocationAllocation`**、经手人 **全体在职**（同 **AS-INV-DEP-005-SDD**） |
| 编排权威 | `AS-INV-DEP-015-科室货位分配单.md` |
| 方法权威 | `DM-WKF-006` §6.1.22 **`createLocationAllocation`**；`DM-WKF-008` |
| 严格对齐 | IF **IF-DEP-LA-01～11** |

### 1.1 术语

| 项 | 约定 |
| --- | --- |
| **`bus_no`** | 序号键 **`DLA`** |
| 分配库房 | **`purposeLocationId`**；**`LocationForm.DEPARTMENT_PHARMACY`** |
| 同意 | **DEP-LA-SDD-R-001** = **WHS-LA-SDD-R-001**；**非**财务审批 |

## 2. 代码结构

```text
com/openhis/health/application/inventory/department/locationallocation/
  service/InventoryDepartmentLocationAllocationAppService.java
  request/   LoadDepartmentLocationAllocationFormInitRequest …
  response/
  dto/       LocationAllocationListRowDto 族（或 GainLoss 命名对偶 **LocationAllocationLineDto**）
  mapper/    InventoryDepartmentLocationAllocationMapper / MapperImpl
```

### 2.1 依赖注入（与科室损益位置 API 替换思路一致）

| 依赖 | 用途 |
| --- | --- |
| `LocationQueryService#listAllActiveDepartmentPharmacies` | IF-DEP-LA-01/02/04/11 科室药房 + 货位启用过滤 |
| `PractitionerRoleScopeLoader#listAllActivePractitionersForInventoryDocHandlerSelect` | IF-DEP-LA-01 经手人（全体在职 + 拼音） |
| `CurrentManagedLocationIdsResolver` | 管辖 Gate |
| `SupplyRequestDomainService#createLocationAllocation` | IF-DEP-LA-04/05 |
| `SupplyDeliveryDomainService#createTransferDelivery` | IF-DEP-LA-08 |
| `InventoryItemDomainService` | IF-DEP-LA-08 源减目增 / `createInventoryItem` |

### 2.2 领域方法白名单

同 **WHS-016 §2.2**；`type_enum` 固定 **`DEPT_LOCATION_ALLOCATION`**；**禁止** `createTransfer` 建调拨单；同意必落 **`createTransferDelivery`**。

## 3. 应用服务接口

**HTTP**：`POST /api/app/inventoryDepartmentLocationAllocation/{methodName}`

| IF | 方法 |
| --- | --- |
| IF-DEP-LA-01 | `loadDepartmentLocationAllocationFormInit` |
| IF-DEP-LA-02 | `pageDepartmentLocationAllocations` |
| IF-DEP-LA-03 | `getDepartmentLocationAllocationDetail` |
| IF-DEP-LA-04 | `createDepartmentLocationAllocation` |
| IF-DEP-LA-05 | `updateDepartmentLocationAllocation` |
| IF-DEP-LA-06 | `submitDepartmentLocationAllocationApproval` |
| IF-DEP-LA-07 | `withdrawDepartmentLocationAllocationApproval` |
| IF-DEP-LA-08 | `agreeDepartmentLocationAllocation` |
| IF-DEP-LA-09 | `rejectDepartmentLocationAllocation` |
| IF-DEP-LA-10 | `removeDepartmentLocationAllocation` |
| IF-DEP-LA-11 | `pageProductsForDepartmentLocationAllocation` |

### 3.1 科室差异要点（相对 WHS-LA）

| 项 | 科室药房 |
| --- | --- |
| init 库位 | **`listAllActiveDepartmentPharmacies`** + 启用货位过滤 + Gate |
| init 经手人 | **`listAllActivePractitionersForInventoryDocHandlerSelect`** → **`pharmacistOptions`** |
| 门控 | **`LocationForm.DEPARTMENT_PHARMACY`**；**`DEP_LA_002`** |
| 行 **`typeEnum`** | **`DEPT_LOCATION_ALLOCATION`** |
| 同意 | **`createTransferDelivery`** + **InventoryItem** 挪移；**无**财务审批、**无**调入壳单 |

## 4. 写库顺序（IF-DEP-LA-08）

1. **`agreeRequest`**
2. **`flushPendingChanges`** + 回读 AGREE
3. **`createTransferDelivery`**
4. 逐行 **`decreaseQuantity`**（源 store）→ **`increaseQuantity`** / **`createInventoryItem`**（目的 store）
5. **禁止** `createTransfer` 建调拨单 / 调入壳单

## 5. 应用层交付（待生成）

| 项 | 计划 FQCN |
| --- | --- |
| 应用服务 | `…department.locationallocation.service.InventoryDepartmentLocationAllocationAppService` |
| 错误码 | `DEP_LA_001`～`DEP_LA_105`（映射 **EX-DEP-LA-***） |

## 6. 变更历史

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| v2026.11.19-loc | 2026-11-19 | **货位对齐 DD-库存货位 v1.21/v1.22**：①写路径明细行 `source/purposeLocationStoreId` 优先落库（单头仅兼容回落；退领/退库禁只写单头丢 id）；②盘点/损益/领用/退领等 purpose 空←source 镜像，写门禁检**有效货位**；③展示有货位才显名、空货位空着，**禁止「库房级」占位**；④明细列顺序货位→备注→操作；⑤详情 enrich `*LocationStoreName` 空 id 写空串 |
| v0.2 | 2026-11-19 | 同意必落 **`createTransferDelivery`** + 库存挪移 |
| v0.1 | 2026-11-19 | 初稿：科室对偶 **WHS-016-SDD** · **`DLA`** |