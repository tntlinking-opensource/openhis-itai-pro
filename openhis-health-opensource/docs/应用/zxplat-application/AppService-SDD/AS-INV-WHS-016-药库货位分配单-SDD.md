# 药库货位分配单 · 应用服务详细设计（SDD）

> 编码：AS-INV-WHS-016-SDD  
> 版本：v0.3 | 日期：2026-11-19 | 作者：（待填）

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| 模块 | 药库货位分配单应用服务（库存 · 药库 · **`CABINET_LOCATION_ALLOCATION`**，与 **`SupplyType#CABINET_LOCATION_ALLOCATION#getCode()`** 一致） |
| 边界 | 编排 **SupplyRequest** **`createLocationAllocation`** 建单、修订、审批、删除；**审批同意**后：**`createTransferDelivery`** + 逐行 **`InventoryItem` 源减目增 / `createInventoryItem`**（**同一 `location_id`**）；**本库房总量不变**；**禁止** `createTransfer` 建调拨单、**禁止**调入壳单、**禁止** `createStocktakingDelivery` / `createSupplyDelivery`（单侧损益发放）；**不进** `requiresFinanceApproval` |
| 编排权威 | `AS-INV-WHS-016-药库货位分配单.md`（**v0.2**）§2、§4 |
| 方法权威 | `DM-WKF-006` §6.1.22；`DM-WKF-005` §6.1.2 **`createTransferDelivery`**；`DM-WKF-008` §3；`DM-ADM-003` §6.2 |
| 严格对齐 | IF **IF-WHS-LA-01～11** 与 AS 母表一致 |
| 实现阶段口径 | **目标态全量契约**（应用层代码待生成） |

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| 字段口径 | API：**`sourceLocationStoreId`（只读）** / **`purposeLocationStoreId`** / **`allocateQuantity`**（拆零 **>0**）→ 落库 **`source_location_store_id` / `purpose_location_store_id` / `item_quantity`**（**DM-WKF-006 §3**、§6.1.22） |
| **`bus_no` 生成** | **`BusinessSequenceService#getSeqByDay`**；序号键 **`CLA`**；回退 **`SR`** |
| 分配库房 | **`purposeLocationId`**；持久化 **`source_location_id` = `purpose_location_id`** |
| init 药库列表 | 仅返回**至少一启用 STORE 货位**的药库 id（QueryService 过滤后再 **`CurrentManagedLocationIdsResolver`**） |
| 事务口径 | **IF-WHS-LA-08** 默认单事务：**`agreeRequest` → `flush` → `createTransferDelivery` → 逐行库存挪移**，失败整单回滚 |

### 1.3 与 AS / DM 的实现裁决（强制）

| 裁决 ID | 内容 |
| --- | --- |
| **WHS-LA-SDD-R-001** | **IF-WHS-LA-08**：**`agreeRequest`** → **`flushPendingChanges`** → **`SupplyDeliveryDomainService#createTransferDelivery(CreateTransferDeliveryCommand)`**（双侧 COMPLETED；`type_enum`=`CABINET_LOCATION_ALLOCATION`）→ 按行：① 源 **`InventoryMatchKey`**（含 **`source_location_store_id`**）**`decreaseQuantity`**；② 目的键（含 **`purpose_location_store_id`**）**`increaseQuantity`** / **`createInventoryItem`**。**禁止**跨 `location_id`、**禁止** `createTransfer` 建单、**禁止**调入壳单。 |
| **WHS-LA-SDD-R-002** | **IF-WHS-LA-05 修订**：**`CreateLocationAllocationCommand`** 首行带 **`busNo`** → **`assertLocationAllocationLinesRevisable`** → 软删重插；**不**发 **`SupplyRequestCreatedEvent`**。 |
| **WHS-LA-SDD-R-003** | 同意前 Pre：同单内按源库存键聚合 **`item_quantity`**，断言 ≤ **`InventoryItemQueryService`** 可用量。 |
| **WHS-LA-SDD-R-004** | 行校验：**`source_location_store_id` ≠ `purpose_location_store_id`**（含 null 语义：双空亦拒）；非空货位须归属本库且 **STORE** 启用。 |
| **WHS-LA-SDD-R-005** | 时间/操作者：同库房单据 — 草稿 **`apply_time=null`**；**`submitApproval`** 写 **`apply_time`**；**`practitionerId`** 请求体必填。 |
| **WHS-LA-SDD-R-006** | **IF-WHS-LA-11**：响应 **`locationStoreId` 只读**（映射库存行 `location_store_id`，可 null）；用户仅填 **`purposeLocationStoreId`** + **`allocateQuantity`**。 |

## 2. 代码结构

```text
com/openhis/health/application/inventory/warehouse/locationallocation/
  service/
    InventoryWarehouseLocationAllocationAppService.java
  request/
    LoadLocationAllocationFormInitRequest.java
    PageLocationAllocationsRequest.java
    GetLocationAllocationDetailRequest.java
    CreateLocationAllocationRequest.java
    UpdateLocationAllocationRequest.java
    SubmitLocationAllocationApprovalRequest.java
    WithdrawLocationAllocationApprovalRequest.java
    AgreeLocationAllocationRequest.java
    RejectLocationAllocationRequest.java
    RemoveLocationAllocationRequest.java
    PageProductsForLocationAllocationRequest.java
  response/
    LoadLocationAllocationFormInitResponse.java
    PageLocationAllocationsResponse.java
    GetLocationAllocationDetailResponse.java
    CreateLocationAllocationResponse.java
    UpdateLocationAllocationResponse.java
    SubmitLocationAllocationApprovalResponse.java
    WithdrawLocationAllocationApprovalResponse.java
    AgreeLocationAllocationResponse.java
    RejectLocationAllocationResponse.java
    RemoveLocationAllocationResponse.java
    PageProductsForLocationAllocationResponse.java
  dto/
    LocationAllocationListRowDto.java
    LocationAllocationLineDto.java
    LocationAllocationDetailLineDto.java
    LocationAllocationProductRowDto.java
  mapper/
    InventoryWarehouseLocationAllocationMapper.java
    InventoryWarehouseLocationAllocationMapperImpl.java
```

### 2.1 依赖注入表

| 依赖 | 用途 |
| --- | --- |
| `CurrentManagedOrganizationIdsResolver` | 会话科室 |
| `CurrentOperatorResolver` | 操作人 |
| `PageWindowGate` | 分页边界 |
| `BusinessSequenceService` | **`bus_no`（`CLA`）** |
| `SupplyRequestDomainService` | **`createLocationAllocation`**、审批链、**`removeByBusNo`**、**`flushPendingChanges`** |
| `SupplyRequestQueryService` | 详情/校验/列表 |
| `SupplyDeliveryDomainService` | **`createTransferDelivery`**（IF-WHS-LA-08） |
| `SupplyDeliveryQueryService` | 同意防重（已有 COMPLETED 发放则拒） |
| `InventoryItemDomainService` | **`decreaseQuantity`** / **`increaseQuantity`** / **`createInventoryItem`** |
| `InventoryItemQueryService` | 选品、可用量、匹配键定位 |
| `LocationQueryService` | **`listAllActiveWarehouses`**、**`hasActiveStoreUnder`**、**`listActiveStoresByParentLocationId`**（IF-WHS-LA-01/11） |
| `CurrentManagedLocationIdsResolver` | 管辖门控 |
| `PractitionerQueryService` / `PractitionerRoleScopeLoader` / `WhaleRoleLookup` | IF-WHS-LA-01 人员下拉 |
| `ProductDefinitionBatchLoader` 等 | 选品/详情装配 |
| `InventoryWarehouseLocationAllocationMapper` | DTO 装配 |

### 2.2 领域方法白名单

| 类型 | 方法 | 用于 IF |
| --- | --- | --- |
| `LocationQueryService` | **`listAllActiveWarehouses`**、**`hasActiveStoreUnder`**、**`listActiveStoresByParentLocationId`** | IF-WHS-LA-01（init 过滤）、02、04、05、11（目的货位下拉） |
| `CurrentManagedLocationIdsResolver` | **`narrowActiveLocationsByManaged`**、**`gatedLocationIdsFromActive`** | IF-WHS-LA-01～05、11 |
| `SupplyRequestDomainService` | **`createLocationAllocation`** | IF-WHS-LA-04、05 |
| `SupplyRequestDomainService` | **`submitApproval`** / **`withdrawApproval`** / **`agreeRequest`** / **`rejectRequest`** / **`removeByBusNo`** | IF-WHS-LA-06～10 |
| `SupplyRequestQueryService` | **`getSupplyByBusNo`**、**`supplyRequestValidation`**、**`verifyAbleEdit`**、列表三件套 | 多 IF |
| `SupplyDeliveryDomainService` | **`createTransferDelivery`** | IF-WHS-LA-08 |
| `SupplyDeliveryQueryService` | **`findRequestIdsHavingCompletedDelivery`**（防重） | IF-WHS-LA-08 Pre |
| `InventoryItemDomainService` | **`decreaseQuantity`** / **`increaseQuantity`** / **`createInventoryItem`** | IF-WHS-LA-08 |
| `InventoryItemQueryService` | **`queryInventoryItemsByPage`**、**`calculateTotalAvailableInventory`**、**`findFirstIdByInventoryMatchKey`** | IF-WHS-LA-11、08 Pre |
| `SupplyRequestDomainService` | **`flushPendingChanges`** | IF-WHS-LA-08 |

**禁止白名单**：**`createTransfer`**（建调拨单）、**`createStocktakingDelivery`**、**`createSupplyDelivery`**（单侧损益发放；本场景用双侧 **`createTransferDelivery`**）。

### 2.3 枚举、字典与值集（DM 与代码可追溯）

| 类别 | 代码实现锚点 | DM 追溯锚点 | 说明 |
| --- | --- | --- | --- |
| 单据类型 | **`CreateLocationAllocationRequest`** 根 **`CABINET_LOCATION_ALLOCATION`** | `DM-WKF-006` §4.1.6 type **35** | IF-WHS-LA-04/05 |
| 单据状态 | 列表/Init **`SupplyStatus#getCode()`** | `DM-WKF-006` §4.2 | 审批链 |
| 行数量 | **`LocationAllocationLineDto.allocateQuantity`** → **`item_quantity`** | §6.1.22 | **>0** 拆零 |
| 源/目的货位 | **`sourceLocationStoreId`** / **`purposeLocationStoreId`** | §6.1.22 · **BR-SR-022** | 源只读 |
| **`SupplyType`** | **`com.zxplat.domain.share.enums.SupplyType`** | §4.1 | 全 IF |

## 3. 按接口 ID 命名展开

### 3.1 应用服务接口（方法白名单）

| IF | 应用服务方法（英文） | 中文方法名 | HTTP |
| --- | --- | --- | --- |
| IF-WHS-LA-01 | `loadLocationAllocationFormInit` | 进入货位分配页面初始化 | `POST /api/app/inventoryWarehouseLocationAllocation/loadLocationAllocationFormInit` |
| IF-WHS-LA-02 | `pageLocationAllocations` | 货位分配单分页列表 | `POST /api/app/inventoryWarehouseLocationAllocation/pageLocationAllocations` |
| IF-WHS-LA-03 | `getLocationAllocationDetail` | 货位分配单详情 | `POST /api/app/inventoryWarehouseLocationAllocation/getLocationAllocationDetail` |
| IF-WHS-LA-04 | `createLocationAllocation` | 新建货位分配单 | `POST /api/app/inventoryWarehouseLocationAllocation/createLocationAllocation` |
| IF-WHS-LA-05 | `updateLocationAllocation` | 编辑货位分配单 | `POST /api/app/inventoryWarehouseLocationAllocation/updateLocationAllocation` |
| IF-WHS-LA-06 | `submitLocationAllocationApproval` | 提交审批 | `POST /api/app/inventoryWarehouseLocationAllocation/submitLocationAllocationApproval` |
| IF-WHS-LA-07 | `withdrawLocationAllocationApproval` | 撤回审批 | `POST /api/app/inventoryWarehouseLocationAllocation/withdrawLocationAllocationApproval` |
| IF-WHS-LA-08 | `agreeLocationAllocation` | 审批同意 | `POST /api/app/inventoryWarehouseLocationAllocation/agreeLocationAllocation` |
| IF-WHS-LA-09 | `rejectLocationAllocation` | 审批驳回 | `POST /api/app/inventoryWarehouseLocationAllocation/rejectLocationAllocation` |
| IF-WHS-LA-10 | `removeLocationAllocation` | 删除单据 | `POST /api/app/inventoryWarehouseLocationAllocation/removeLocationAllocation` |
| IF-WHS-LA-11 | `pageProductsForLocationAllocation` | 货位分配选品检索 | `POST /api/app/inventoryWarehouseLocationAllocation/pageProductsForLocationAllocation` |

**HTTP 路径生成规则**：**`POST /api/app/inventoryWarehouseLocationAllocation/{methodName}`**。

### 3.1.1 编排约定

Gate / Pre / Cmd / Asm 同 **AS-INV-WHS-007-SDD §3.1.1**。

### 3.2 IF-WHS-LA-01 `loadLocationAllocationFormInit`

**Response 要点**：**`warehouseLocationOptions`**（仅含启用货位药库）；**`inboundItemTableTypeOptions`**；**`statusOptions`**；可选人员下拉。

**领域编排序列**：**`listAllActiveWarehouses`** → 逐库 **`hasActiveStoreUnder`**（**DM-ADM-003 §6.2.16c**）过滤 → **`narrowActiveLocationsByManaged`** → Mapper。

**失败码**：`WHS_LA_101`（**EX-WHS-LA-101**）

### 3.3 IF-WHS-LA-02 `pageLocationAllocations`

**Request**：**`purposeLocationId`**、**`statusEnum`**、**`keyword`**、分页、日期窗；可选 **`locationStoreId`**（行级 OR 筛）。

**Cmd 只读**：**`typeEnum=CABINET_LOCATION_ALLOCATION`**；**`bus_no` 去重分页**（同盘库/出库列表策略）。

### 3.4 IF-WHS-LA-03 `getLocationAllocationDetail`

**Response DTO**：**`LocationAllocationDetailLineDto`** 含 **`sourceLocationStoreId`（只读展示）**、**`purposeLocationStoreId`**、**`allocateQuantity`**、批号、效期、货位名。

### 3.5 IF-WHS-LA-04 / 05 建单与修订

**Request 行 **`LocationAllocationLineDto`**：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `itemTable` / `itemId` | String / Long | Y | 品 |
| `lotNumber` | String | Y | 批号 |
| `supplierId` | Long | 条件 | 与源库存一致 |
| `sourceLocationStoreId` | Long | N | 只读语义，须与选品行一致 |
| `purposeLocationStoreId` | Long | N | 用户填 |
| `allocateQuantity` | BigDecimal | Y | 拆零 **>0** |
| `unitCode` | String | Y | 操作单位 |

**Cmd**：Mapper → **`CreateLocationAllocationCommand`** → **`SupplyRequestDomainService#createLocationAllocation`**。

**修订**：**WHS-LA-SDD-R-002**。

### 3.6 IF-WHS-LA-06～07、09～10

同 **AS-INV-WHS-003-SDD** 审批/删除序列；类型门控 **`CABINET_LOCATION_ALLOCATION`**。

### 3.7 IF-WHS-LA-08 `agreeLocationAllocation`（审批同意 · 核心）

**Request**：**`busNo`**

**Response**：**`statusEnum=AGREE`**

**失败码**：`WHS_LA_003`、`WHS_LA_104`、`WHS_LA_007`

**领域编排序列（严格顺序）**

| 序号 | 阶段 | 调用 | 说明 |
| --- | --- | --- | --- |
| 1 | Gate | 审批权限 |  |
| 2 | Pre | **`getSupplyByBusNo`** | 状态 **`APPROVAL`** |
| 3 | Pre | **`supplyRequestValidation`** | 防重复同意 |
| 4 | Pre | **`findRequestIdsHavingCompletedDelivery`** | 已有发放则拒 |
| 5 | Pre | **WHS-LA-SDD-R-003** 源键累计量 vs 可用量 |  |
| 6 | Cmd | **`agreeRequest(AgreeRequestCommand)`** | **写库点** **`AGREE`** |
| 7 | Cmd | **`flushPendingChanges`** |  |
| 8 | Pre | **`getSupplyByBusNo`** | 取同意后行 |
| 9 | Cmd | **`createTransferDelivery(CreateTransferDeliveryCommand)`** | **写库点** 双侧发放 |
| 10 | Cmd | 逐行：**`decreaseQuantity`** → **`increaseQuantity`** / **`createInventoryItem`** | **WHS-LA-SDD-R-001** |
| 11 | Asm | **`toAgreeLocationAllocationResponse`** |  |

**禁止**：本 IF **不得**调用 **`createTransfer`**（建调拨单）、**`createSupplyDelivery`**、**`createStocktakingDelivery`**；**不得**生成调入壳单。

### 3.8 IF-WHS-LA-11 `pageProductsForLocationAllocation`

**Request**：**`purposeLocationId`**（Y）、**`productTableName`**、分页、**`keyword`**、可选 **`positiveQuantityOnly`**

**Response 行 **`LocationAllocationProductRowDto`**：

| 字段 | 说明 |
| --- | --- |
| `lotNumber` | UI 必展示 |
| `locationStoreId` | **只读**（可 null=库房级） |
| `availableQuantity` | 可用量（SPLIT）；前端选中后**分配数量默认=该可用量换算至展示带**（同盘点实盘默认账面） |
| `inventoryItemId` |  |
| `unitBands` | 同进货选品 |

**Gate**：**`purposeLocationId`** ∈ **IF-WHS-LA-01** 同源门控。

**前端回填（非后端写库）**：选中选品行后预填 `allocateQuantity` = `inventoryPickAvailableQtyAsStockDisplay`；落库仍按 SPLIT；可改小，同意前仍校验源可用量。

## 4. QueryService 与事件刷新

| 读路径 | 数据源 | 说明 |
| --- | --- | --- |
| 列表/详情 | **`SupplyRequestQueryService`** + **`wkf_supply_request`** | 禁止用替代读模型 |
| 选品 | **`InventoryItemQueryService`** + **ProductDefinition** | 含 `location_store_id` |
| 投影 | **SupplyRequest** 领域事件 | 列表/待办 |

## 5. 写库顺序（核心写接口视角）

| IF | 事务内顺序（摘要） |
| --- | --- |
| IF-WHS-LA-04 | **`createLocationAllocation`** → INSERT → **CreatedEvent** |
| IF-WHS-LA-05 | 软删旧行 → INSERT（**不发 CreatedEvent**） |
| IF-WHS-LA-06～09 | 状态更新 + 事件 |
| IF-WHS-LA-08 | **`agreeRequest`** → **`flush`** → **`createTransferDelivery`** → **逐行 `wkf_inventory_item` 源减目增** |

## 6. 非功能性需求实现（承诺表）

| 类别 | 承诺 |
| --- | --- |
| 性能 | 选品分页；大批量同意可批处理库存更新 |
| 幂等 | 同意/提交重复请求幂等 |
| 并发 | 乐观锁 **`version`** |
| 一致性 | 同意与货位库存一致；本库 Σ 不变 |
| 审计 | 审批人、源/目的货位、数量可追溯 |

## 7. 测试要点

| 类别 | 要点 |
| --- | --- |
| 正向 | 新建 → 选品（分配数量默认=源可用量）→ 提交 → 同意；源减目增；总量不变 |
| 默认数量 | 选品后分配数量预填源可用量（展示带）；改小可保存；改大超可用量拒绝 |
| 拆分 | 同源两行两目的；累计量门禁 |
| init | 无货位药库不在下拉 |
| 负向 | 双空货位、源=目的、源不足、跨库 |
| 禁止 | 同意后不生成调入壳单、不调 **`createTransfer`** |

## 8. 变更历史

| 版本 | 日期 | 变更摘要 |
| --- | --- | --- |
| v2026.11.19-loc | 2026-11-19 | **货位对齐 DD-库存货位 v1.21/v1.22**：①写路径明细行 `source/purposeLocationStoreId` 优先落库（单头仅兼容回落；退领/退库禁只写单头丢 id）；②盘点/损益/领用/退领等 purpose 空←source 镜像，写门禁检**有效货位**；③展示有货位才显名、空货位空着，**禁止「库房级」占位**；④明细列顺序货位→备注→操作；⑤详情 enrich `*LocationStoreName` 空 id 写空串 |
| v0.4 | 2026-11-19 | **代码先行回写**：选品行 `availableQuantity` → 前端默认分配数量（展示带）；对齐 **AS-INV-WHS-016 v0.4** |
| v0.3 | 2026-11-19 | IF-01 显式 **`hasActiveStoreUnder`**（对齐 **DM-ADM-003 v1.7**） |
| v0.2 | 2026-11-19 | 同意必落 **`createTransferDelivery`** + 库存挪移（与其它执行单据同构） |
| v0.1 | 2026-11-19 | 初稿：**`CABINET_LOCATION_ALLOCATION`** · **`createLocationAllocation`** |

### 8.1 目标态待生成（应用层）

| 项 | 计划 FQCN |
| --- | --- |
| 应用服务 | **`InventoryWarehouseLocationAllocationAppService`** |
| 领域命令 | **`CreateLocationAllocationCommand`**（**DM-WKF-006-SDD** §5.1） |

---

**文档负责人**：（待填） · **评审**：（待填）