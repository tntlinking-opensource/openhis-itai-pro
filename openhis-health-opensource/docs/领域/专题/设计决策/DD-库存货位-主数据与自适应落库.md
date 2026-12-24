# 库存货位：主数据、分账粒度与自适应落库

> **文档性质**：改造基线（按本文落地 = 对话定稿效果）  
> **定稿日期**：2026-11-16  
> **对话来源**：货位需求识别 → 可选启用 / 自然键 / 调拨扩展 / 启停级联 / 发药选货位 → 主数据选型（Location 形态 + bus_no）→ 业务表字段清单 → 产品自适应原则  
> **状态**：**已落地可验收**（无首期拆分：主数据/迁移/自然键；库存全单据建单+同意链货位；门诊发药手调货位→批号；住院发药/DeviceDispense 回写货位；17 个库存主 pane 自适应；汇总领药按货位拆组；**模式 B** DM/AS/SDD 见 §8）
> **后续实现依据**：本文优先于尚未回写的 DM/AS 片段中「货位在外 / 不含货位 / 货位不进自然键」等旧口径

> **形态码定稿**：货位 `form_enum` = **`STORE`**（`LocationForm.STORE`）；`parent_id` = 父库房；`bus_no` = 父.bus_no + "." + 本段。  
> **扣减口径**：`allocateAndDecrease` / `allocateWarehouseMovement` 在传入 `locationStoreId` 时只扣该货位；未传则可同库跨货位 FEFO（发药）。调拨允许同 `locationId`、不同货位。

---

## 1. 要解决什么

| 原状 | 定稿目标 |
|------|----------|
| 库存按库房（`location_id`）分账；`location_store_id` 列预留但写路径常置 null | **产品级支持货位**；库存可按货位分条 |
| 药库/药房/科室药房为扁平 Location，无货位子节点 | 货位为库房下子 Location（新形态 + `parent_id`/`bus_no`） |
| 库存明细 AS / 快照明确「不含货位」 | 有货位的库房：明细、停供、查询、备份均到货位 |
| 权限、单据头、FEFO 均按库房 | **权限仍跟库房**；单据/发药在「该库房已启用货位」时自然选到货位 |

**非目标（首期）**：独立货位权限；Request（医嘱申请）落货位；全局强制全院建货位。  
**已定（2026-11-19）**：独立 **货位分配单**（三端 `SupplyType`，与调拨无关）——见 **§6.5**；废止「换货位仅靠调拨扩展、不新增单据类型」旧口径。

---

## 2. 总原则（产品级）

1. **货位是扩展能力，不是全院刚需。** 未维护货位的库房，前后端行为与**现在完全一致**。  
2. **按库房启用，不按全院开关。** 某药房有货位 ≠ 其它药房必须有货位。  
3. **自适应，不生硬。** 当前选中库房下存在**启用态**货位 → 走有货位逻辑并展示货位控件；否则不出现货位选项/列，不逼选。  
4. **该库房有启用货位时，货位仍可选**：新进/改账可落具体货位，**也可** `location_store_id = null` 挂在库房/药房级；存量无货位行正常展示与继续业务，**禁止**建货位或展示层静默归并到首货位。  
5. **权限只认父库房**（`adm_pr_assign.location_id` / 管辖库房）；能管该库房即能管其下货位。  
6. **FIFO/FEFO 算法不变**；命中哪条库存行就带出哪个货位（不是「固定取第一个货位」）。  
7. **库房内整理货位 = 独立「货位分配」单据**（药库/药房/科室各一 `SupplyType`）：选现库存带出源货位（可空=库房级），只填目的货位（可空=放回库房级）；同库房总量不变；**与调拨无关**（不生成调入壳单）。跨库房移库仍走调拨。

---

## 3. 术语

| 业务说法 | 模型落点 |
|----------|----------|
| 药库 / 药房 / 科室药房 | `adm_location`，`form_enum` = `WAREHOUSE` / `PHARMACY` / `DEPARTMENT_PHARMACY`；业务外键常称 **`location_id`** |
| 货位（药柜/货架等） | 同表 `adm_location` 子节点，`LocationForm` = **`STORE`**（已定）；`parent_id` = 父库房；`bus_no` = `父.bus_no + "." + 本段` |
| 库存行上的货位外键 | 业务表字段 **`location_store_id`** → 货位行的 `adm_location.id` |
| 「科室药柜」三级库房 | 仍是 **`DEPARTMENT_PHARMACY`**，**不是**本 DD 的货位 |

> **`adm_location` 表本身没有 `location_store_id` 列。** 该字段只出现在库存及相关业务表上。

---

## 4. 主数据与双字段分工

### 4.1 推荐形态（已定）

```text
adm_location（库房）WAREHOUSE / PHARMACY / DEPARTMENT_PHARMACY
    └── adm_location（货位）新 LocationForm
         parent_id = 库房.id
         bus_no    = 库房.bus_no + "." + 本段

业务事实表：
  location_id       = 库房 id   （权限、单据头、FEFO 范围、期初闸门等仍认它）
  location_store_id = 货位 id   （可空；未启用货位须 null；已启用时可空=库房级，或填该库启用态货位）
```

**否决**：

- 库存行把 `location_id` 改成货位 id（权限/单据/FEFO 全面炸裂）。  
- 另起独立货位表（与 Location 启停、命名、bus_no 重复造轮子）。

### 4.2 启停级联（与库存数量无关）

对齐「库房可无库存门槛停用」的宽松度，并增加父子级联：

| 动作 | 结果 |
|------|------|
| 库房停用 | **自动停用**其下全部货位 |
| 该库房下货位**全部**停用 | **自动停用**该库房 |
| 货位启用 | **自动启用**其父库房 |
| 库房从停用再启用 | **不**自动启用其下货位（货位保持停用，直至人工启用某一货位） |

货位停用/废弃：**不看**该货位是否仍有库存数量。

### 4.3 「该库房已启用货位」判定

该库房 `id` 下存在至少一条 **启用态**（`status_enum = ACTIVE`）且形态为货位的子 Location。  
前后端、写校验共用这一判定（能力探测），禁止另搞全局配置开关。

---

## 5. 库存分账与自然键

### 5.1 未启用货位的库房

- 与现状一致：自然键 **五元组**  
  `location_id + item_table + item_id + lot_number + supplier_id`  
- `location_store_id` 恒为 null。

### 5.2 已启用货位的库房

- 库存**可以**按货位分条，也可继续挂库房级：  
  - 选了货位 → 自然键为 **六元组**（五元组 + 非空 `location_store_id`）；  
  - 未选货位 → 仍写 **`location_store_id = null` 的库房级行**（与五元组 +「无货位行」匹配语义一致），**允许与同库有货位行并存**。  
- 库房出现启用货位后，**新进/改账**货位**可选**；**存量** `location_store_id = null` 行**保持原量、正常展示与业务扣加、不自动归并**；若院方要把数量迁入货位，须通过业务入库或同库调拨等显式操作。  
- **停供 / 恢复**作用在库存明细行上 → 有货位则停到**货位级**（可停 A 柜某品，B 柜同品仍供）；库房级无货位行按行停供；不提供「一键停整库房」新产品能力。

### 5.3 存量与货位主数据

- **不在**创建或启用货位时自动归并库存；禁止静默把全库无货位量塞进「第一个」货位。  
- 若院方确须批量归位，须**独立运维操作**（显式调用领域迁移能力或等价脚本），与日常建货位解耦；迁移后日常分配仍走 FIFO/FEFO。

---

## 6. 业务行为

### 6.1 库房写操作（进/出/退/请领/调拨/盘点/损益/期初等）

| 库房状态 | 行为 |
|----------|------|
| 无启用货位 | 与现在相同，不传货位；单头/明细均不出现货位控件 |
| 有启用货位 | **货位在明细行**可选落 `source_location_store_id` / `purpose_location_store_id`（见 §7）；空=挂库房级；**单头只挂库房**，不挂货位 |

**行级货位两类（2026-11-17；可选口径 2026-11-19）**

| 类型 | 含义 | 交互 | 适用 |
|------|------|------|------|
| 现所在（查） | 库存行真实所在货位；无货位行展示空 | **只读**，随选品/库存带回，禁止手改；空表示库房级存量 | 出库/调拨/请领等源侧；盘点/损益/领用/退等从现库带出的行 |
| 要落到（填） | 本行入库/调入可选落的货位 | 明细列下拉；**非必选**；默认：最新效期 → 数量多 → 创建/更新时间更新的；该库从未放过该品则空、可手填亦可保持空 | 出库目的、调拨目的、请领目的、进货/订货/请购目的等 |

一张单据可多行落**不同**货位。

**关联/带单预填**：按**源单明细行**拷贝 `source/purpose_location_store_id` 到目标行（非单头刷整单）。订货←请购：不把科室申请货位写入订货药库行。同意链壳单仍按上行拷贝。

调拨示例（跨库房；同库整理请走 **§6.5 货位分配**）：

- A 房·货位1 → B 房·货位2（可同行不同目的货位）  
- 一端库房无货位 → 该端行 store 为空

### 6.5 货位分配单（库房内整理，2026-11-19）

| 项 | 口径 |
|----|------|
| **产品语义** | 在**同一库房**内整理「药放哪」：上架、下架回库房级、货位间换位/归拢/清空；**本库房总库存永不增减** |
| **单据类型** | `CABINET_LOCATION_ALLOCATION` / `PHARMACY_LOCATION_ALLOCATION` / `DEPT_LOCATION_ALLOCATION`（**DM-WKF-006 §4.1.6**） |
| **开单前提** | 该库房须**已启用至少一货位**；未启用则菜单/init 不提供本单 |
| **单头** | 只选一个库房（药库/药房/科室药房形态各自端） |
| **选品** | 从本库现库存批号行查出；**源货位只读带回**（可空=挂库房级），禁止手改源货位；**分配数量默认=源可用量（展示带）**（同盘点实盘默认账面 / 出库默认可用量），用户可改小 |
| **明细（扁平行）** | 每行：源库存事实 + **目的货位（可空=回库房级）** + 数量；同一源批可拆多行到多目的 |
| **流程** | 保存 → 提审 → 审批同意 → **`createTransferDelivery`** + 源货位减、目的货位加；**无对端壳单**；**不进财务审批白名单** |
| **与调拨** | **单据类型无关**（禁止用调出/调入表达本场景）；同意发放**复用** `createTransferDelivery` 双侧能力（与调拨同意落账同构） |

### 6.2 发药 / 耗材发放

- **FIFO/FEFO 不变**，在**同一库房**候选行中分配；命中哪条库存行就带出哪个 `locationStoreId`（可空=库房级）。  
- **落库时点（硬口径）**：`location_store_id` 与批号**同期**写入发放事实——**门诊**药品/耗材签发（`replaceFifoDraft*`）即回写；**住院药品**签发**不建发放**（BR-IP-ORD-005 / BR-IP-ORD-018），货位在**护士执行** `generateDispenseFromExecution` 与批号同期落库；住院临时耗材若走签发 FIFO 则同门诊。**禁止**等到药房核发才首次补货位；住院配药 `prepareMedicationDispense` **须保留**执行已写货位，禁止命令缺字段冲空。核发 `allocateAndDecrease` 仍可按切片再核对/覆盖（发放行已有货位作 preferredStoreId 收窄；同药同库多货位切片歧义时跳过单字段覆盖，库存扣减仍按切片落账）。  
- **门诊**：表格与发药单（含「药品剩余库存」弹窗）均可选手调货位→再选批号；货位可空（挂库房级存量）；**展示**：有货位显示名，无货位空着，**禁止「库房级」占位文案**；`inventoryDetailList`/`locationStoreName` 展示扣减来源。  
- **住院**：不可手调货位/批号；须**展示**扣减货位（slip `locationStoreId/Name` + 只读 `inventoryDetailList` 按品×批×货位分行；剩余库存弹窗含货位列）；**展示同门诊**：有货位才显名，无货位空着，禁「库房级」。  
- 无启用货位的药房：交互与现在一致（无货位层）。

### 6.3 医嘱 Request

- `med_medication_request` / `wkf_device_request`：**不加**货位字段。  
- 开立不选货位；事实库房/货位以 **Dispense** 为准（与现「事实库房在 Dispense」一致）。

### 6.4 查询与展示

- **单据明细列显隐（2026-11-19，唯一规则）**：源库房有 ACTIVE 货位才显**源货位**列，目的库房有才显**目的货位**列；都有都显、都无都藏。**列头固定「源货位」「目的货位」，禁止改成「货位」等别名。** 行填了货位就回显名，没填单元格空着；**禁止写死「库房级」展示文案**。详情 API enrich `*LocationStoreName`（空 id 写空串）；写回 pack 不跟列显隐挂钩；layoutRevision 仅含 hasActive。
- **库存选品下拉货位级（2026-11-19）**：凡按 `wkf_inventory_item` 展开的选品（出库/调拨出/请领/退库/损益/盘点/领用/货位分配等）**一行=一库存事实（品+批+货位）**；下拉须展示 **货位**列（`locationStoreName`，空 id 空串）；选中后带回 `locationStoreId`/`sourceLocationStoreId`（现所在侧含 `purposeLocationStoreId`）写入明细源货位。可用量按 `inventoryItemId` 行级回填，**禁止**同品同批跨货位合计糊成一行。目录型选品（进货/订货/请购/期初）仍不按货位展开。
- **选品列/价文金标准=货位分配（2026-11-19；售价列 2026-11-27 收敛）**：库存批号选品下拉以 **货位分配** `pageProductsForLocationAllocation` 为完善样板——列含货位、**进货价**、批准文号；可用量 `findWarehouseBookCatalogRowsForOrder` 按 `inventoryItemId`；**金额只锚批号进价 `LOT_NUMBER_COST`**（不回落目录 PURCHASE）。**货位分配不取售价**（禁止以缺 `LOT_NUMBER_PRICE` 拒选品；见 `DD-药耗售价策略-批号与目录互斥-2026-11`）。出库/调拨/退库等若仍展示零售价列，与货位分配「只看进价」分列，不得把货位分配绑回批号售价。
- **详情货位名全量 enrich（2026-11-19）**：药库/药房/科室药房**菜单可进的全部库存单据** `get*Detail`（及带单 `getLinkable*`）明细行须经 `InventorySupplyLineLocationStoreNameEnrichSupport` 回填 `*LocationStoreName`；空 id 写空串。禁止只回 id 指望前端下拉 options。盘点/损益/领用等「现所在」单列：落库锚 `purposeLocationStoreId`，详情双侧回填同一 id 供 FE `source-readonly-only`（列头仍「源货位」）；FE `packInvDocLineLocationStoresForApi({ mirrorSourceToPurpose: true })` 把选品源货位镜像为 purpose 再写。
- **行级货位写路径硬口径（2026-11-19）**：FE `packInvDocLineLocationStoresForApi` 把货位打在**明细行**上；BE Mapper **必须**优先取行 `source/purposeLocationStoreId` 写入供应行，单头 `*LocationStoreId` 仅作旧客户端兼容回落。**禁止**只写单头导致行货位被落成 null（历史缺陷：科室退领、科室/药房退库）。盘点/损益/领用/退领等 Mapper 在 purpose 空时镜像 source 再落库；写门禁须对**有效货位**校验（`assertPurposeSideLinesStoresForWriteWhenPresentOrMirroredFromSource`），禁止「先只检 purpose、后镜像落库」绕过归属/启停校验。
- **FE 展示禁「库房级」占位（2026-11-19）**：无货位 id 单元格空着；详情/选品名若带回「库房级」须清洗为空；明细列顺序 **货位 → 备注 → 操作**。
- **FE 货位列显隐与 compact（2026-11-19）**：显隐**只**跟该侧库房是否有 ACTIVE 货位（无 force/行回显绑架）。`bindInvDocCompactColumns` **必须** `getBaseColumns()`；`loadDetail` 先 `await reloadStoreOptionsForWarehouse` 再重装列灌网格。
- **选品禁止自动预填目的货位（2026-11-19）**：货位可选；选品/进货不得按账面默认「1柜」等写入 `purposeLocationStoreId`；未选手选则库存行 `location_store_id` 为空（挂库房级）。  
- 库存明细、备份、相关报表：支持按货位筛选与展示（无货位库房则列为空或不展示，自适应）；**按库存行上真实的 `location_store_id` 分行展示**，禁止在展示层把无货位存量归并到首货位或默认货位。  
- **单据侧栏队列自适应货位筛选**：选定库房后若存在启用货位，侧栏增加货位筛（空则不限）；筛参 `locationStoreId` → 行上 `source_location_store_id` **或** `purpose_location_store_id` 任一匹配（OR）。同一单号多行可不同货位，任一行命中即进列表。  
- 快照必须含货位（见 §7）。
- **读侧报表（2026-11-17 · 模式 B）**：下列能力在「选中库房且该库存在 ACTIVE 货位」时展示货位筛选项，否则不出现控件、请求体不传货位字段（与无货位库房改前行为一致）；**展示**亦按真实货位区分（不仅筛选）：
  - 期初期末明细：筛 `locationStoreId`；列表聚合键 `(itemId, locationStoreId)` 拆行，列出 `locationStoreName`（各货位真实量，禁止跨货位合计贴一行）；
  - 单据详情：筛头级源/目的货位；明细列出源/目的货位名；
  - 追溯码：筛流水货位；流水/指定库房列表展示货位名；
  - 门诊/住院发药、耗材使用：筛发放货位；**明细**列 `locationStoreName`（汇总可不拆货位）；
  - 现库明细 `stock-list`：行级 `location_store_id` + 货位列（已对齐）；
  - 期初单列表：`purposeLocationStoreId` → `wkf_supply_request.purpose_location_store_id`。

---

## 7. 表字段清单

### 7.1 已有（无需加列）

| 表 | 字段 |
|----|------|
| `wkf_inventory_item` | `location_store_id` |
| `cus_trace_number_record` | `location_store_id` |

### 7.2 必须加列

| 表 | 字段 | 说明 |
|----|------|------|
| `wkf_supply_request` | `source_location_store_id`、`purpose_location_store_id` | 单端单据用 purpose；双端（调拨等）两端均可空；未启用货位须空，已启用时可空或填归属货位 |
| `med_medication_dispense` | `location_store_id` | 发放事实货位 |
| `wkf_device_dispense` | `location_store_id` | 耗材发放事实货位 |
| `doc_inventory_item_snapshot` | `location_store_id` | 备份按货位分条；废止「快照不含货位」旧 BR |

### 7.3 明确不加

| 表 / 对象 | 原因 |
|-----------|------|
| `adm_location` | 货位是行，不是列 |
| `wkf_supply_delivery` | 现状即无 `location_id`，库房/货位在 Request；经 `request_id` 带回即可（首期不冗余） |
| `med_medication_request` / `wkf_device_request` | 开立侧不选货位 |
| `adm_pr_assign` | 权限仍挂库房 |
| `adm_location_inventory_opening` | 期初关闭态仍按库房 |

### 7.4 枚举与查询门禁

- `LocationForm` 增加货位码。  
- 所有「列出药库/药房/科室药房」、管辖收窄、单据头库房下拉：**必须排除货位形态**。  
- 现状「库房扁平、停用跳过有子节点门禁」须改为支持 §4.2 级联（实现时改 `LocationDomainService` 相关分支）。

---

## 8. 文档与契约（已回写 / 余量）

**模式 B（2026-11-16）** 已回写下列契约要点（细规以各稿正文为准）：

| 文档 | 状态 |
|------|------|
| `DM-ADM-003` Location | **已对齐**：`LocationForm.STORE`、父子/bus_no、启停级联 |
| `DM-WKF-008` InventoryItem | **已对齐**：条件六元组、停供行级 |
| `DM-DOC-001` / `AS-INV-WHS-004` | **已对齐**：快照与现库/备份**含** `location_store_id`（可空） |
| `DM-WKF-006` SupplyRequest | **已对齐**：`source_location_store_id` / `purpose_location_store_id` + 自适应 BR |
| `DM-MED-002` MedicationDispense | **已对齐**：`location_store_id` 发放事实货位 |
| `DM-WKF-007` DeviceDispense | **已对齐**：`location_store_id` 发放事实货位 |

各库存/发药 **AS-INV-***、**AS-OP/IP-PHA-*** 等应用服务文档**不必**为此单独扩写长章：建单/详情/同意链在对应 IF 上**自适应**携带 `location_store_id`（或供应双端货位列）即可，与本文 §6 一致。

**落地范围（无首期拆分）**：进货/调拨/出库/退库/退供应商/领用退领/盘点/损益/请领/订货/请购/期初/药房·科室入库等建单与前端自适应货位均已接线；退库入库只读壳仅回显货位、无独立建单；汇总领药单按发放事实货位拆组落 `purpose_location_store_id`。

**模式 B 余量回写（2026-11-17）**：§6.4 读侧报表货位筛选已代码落地；前端共用 `use-adaptive-location-store-filter` / `inv-aside-location-store-filter` 探测 ACTIVE 货位；Long 主键 JSON 走 `ToStringSerializer` / `preserveApiIdForRequest`。库存单据工作站侧栏队列货位筛选亦已落地（`Page*Request` + `SupplyRequestDocumentListQuery`）；进货/订货/退库入库/退供应商/药房入库/退库/请购/科室退库等 aside **模板已挂载**货位筛（双端源/目的各一），与请领同构。

**模式 B（2026-11-17 · 关联带单）**：带单按**源单明细行**拷贝货位；AS 薄契约。

**模式 B（2026-11-17 · 行级货位）**：§6.1 改写——单头只挂库房；货位在行；现所在只读 / 要落到手填+默认；侧栏筛 `locationStoreId` OR；前端 `inv-doc-line-location-store`；BE `PurposeLocationStoreDefaultResolver` + 行级 assert。入库只读壳可仍单头回显。

**模式 B（2026-11-19 · v1.21/v1.22 闭环回写）**：下列契约已统一打标 `v2026.11.19-loc` / 对应 DM 修订号，与 §6.2/§6.4 正文一致——

| 文档族 | 回写要点 |
|--------|----------|
| **AS-INV-*** / **AS-OP/IP-PHA-***（含 AS-SDD） | 行级落库优先；镜像门禁；禁「库房级」展示占位；列序货位→备注→操作 |
| **DM-WKF-006** v1.32 + SDD | 供应行货位应用层写/展口径 |
| **DM-WKF-008** v1.0.14 + SDD | 六元组语义不变，交叉引用展示口径 |
| **DM-MED-002** v1.3.23 / **DM-WKF-007** v1.2.17 + SDD | 发放事实货位空则空白 |
| **DM-ADM-003** v1.7.1 + SDD | `hasActiveStoreUnder` 仍为列显隐权威 |
| **DM-DOC-001** | 快照仍含可空 `location_store_id`；展示禁占位不改变列语义 |

---

## 9. 变更记录

| 版本 | 日期 | 说明 |
|------|------|------|
| v1.0 | 2026-11-16 | 对话定稿：可选货位、按库启用、六元组条件、启停级联、调拨扩展、发药门诊可调、表字段清单、自适应产品原则；Delivery/Request 不加列 |
| v1.1 | 2026-11-16 | 模式 B 契约回写：状态「已落地可验收」；§8 标已对齐文档；AS 保持薄契约自适应货位字段 |
| v1.2 | 2026-11-16 | 取消「首期/余量」表述：盘点·损益·请领·订货·期初等全量接线；DM-WKF-007 货位列；汇总单按货位拆组；门诊发药手调货位→批号贯通 |
| v1.3 | 2026-11-17 | 模式 B：§6.4/§8 回写读侧报表货位筛选（期初期末、单据详情、追溯码、发药/耗材报表、期初列表）与 `use-adaptive-location-store-filter` 前端约定 |
| v1.4 | 2026-11-17 | 单据工作站侧栏队列货位筛选落地（公共 Aside 组件 + Page*Request / DocumentListQuery）；§8 取消侧栏「另任务」表述 |
| v1.5 | 2026-11-17 | 侧栏漏接收尾：8 个 aside 补挂 `InvAsideLocationStoreFilter`；药房入库列表 BE 补 `sourceLocationStoreId`；§6.4 明确双端筛与请领同构 |
| v1.6 | 2026-11-17 | 关联带单预填补齐头货位：`LinkableSupplyHeadLocationStoreSupport` + 全量 `getLinkable*Detail`/FE `applyLinkable*`；§6.1 拷贝表；AS-INV-WHS-003 IF-13 |
| v1.7 | 2026-11-17 | 模式 B 存量口径：`createWarehouse` 不再自动归并无货位库存；§5.2 存量 null 行保持至业务落位；§5.3 禁止建货位静默归首货位；§6.4 展示按行真实货位分行 |
| v1.8 | 2026-11-17 | §6.4 报表展示：期初期末按货位拆行；单据详情/追溯/发药/耗材明细出货位列；禁止展示层归首货位 |
| v1.9 | 2026-11-17 | **行级货位**：单头去货位；明细现所在只读/要落到手填+默认；侧栏 `locationStoreId` OR；§6.1/§6.4/§8 对齐 |
| v1.10 | 2026-11-19 | **货位可选**：有启用货位时仍允许 `location_store_id`/行货位为空（挂库房/药房级）；写门禁与前端不再逼选；§2/§4.1/§5.2/§6.1/§7.2 对齐 |
| v1.11 | 2026-11-19 | **详情/报表回显**：已落库货位保存提审后仍显列；详情 enrich `*LocationStoreName`；FE pack 不跟列显隐；§6.4 |
| v1.12 | 2026-11-19 | **列显隐唯一规则**：源/目的库房各自有 ACTIVE 货位才显对应列；都有都显、都无都藏；行未选货位单元格空；layoutRevision 含 hasActive 保首进/切单 |
| v1.13 | 2026-11-19 | **禁自动预填目的货位**：选品 enrich 不再按账面默认货位；FE 选品默认不带 suggestedPurposeStore |
| v1.14 | 2026-11-19 | **库存选品货位级**：全库存批号选品下拉含货位列；BE `locationStoreId`/`locationStoreName` enrich；可用量按 inventoryItemId；§6.4 |
| v1.15 | 2026-11-19 | **选品金标准=货位分配**：列/价文/数量口径以 LA 为样板；出库等 FE 禁止裁零售价·批准文号；§6.4 |
| v1.16 | 2026-11-19 | §6.5 **选品默认分配数量=源可用量（展示带）**，对齐盘点实盘默认账面 / 出库默认可用量；**AS-INV-WHS-016 v0.4** |
| v1.17 | 2026-11-19 | **详情货位名全量 enrich**：三端全部 get*Detail + linkable；盘点等 purpose 落库 + source 回显镜像；FE mirrorSourceToPurpose；§6.4 |
| v1.18 | 2026-11-19 | **FE 货位列禁止被 compact 盖死**：`bindInvDocCompactColumns` 必须 `getBaseColumns()` 现取列；**全部库存主 pane** loadDetail/回灌先 await 探测再重装列；§6.4 |
| v1.19 | 2026-11-19 | **列显隐唯一=hasActive**：废除 force/「库房级」展示；填了回显没填空着；列头固定源/目的货位；§6.4 |
| v1.11 | 2026-11-19 | **货位分配单**：废止「仅调拨换货位、不新增类型」；新增 §6.5；非目标删除「货位调整单据」；对齐 **DM-WKF-006** / **AS-INV-*-货位分配** |
| v1.12 | 2026-11-19 | §6.5 同意链明确 **`createTransferDelivery`** + 库存挪移（与其它执行单据同构，无调入壳单） |
| v1.18 | 2026-11-19 | §6.2 发药验收：门诊表格+发药单弹窗手调货位；住院只读展示扣减货位；FIFO 结果带回并回写 `location_store_id` |
| v1.19 | 2026-11-19 | §6.2 **硬口径**：FIFO 货位与批号在**开药签发 / 护士执行生成发放**即回写 `location_store_id`，禁止仅核发补写 |
| v1.20 | 2026-11-19 | §6.2 **纠偏**：住院药品货位落点=护士执行（非签发 replaceFifo）；配药不得冲空；核发 preferredStoreId 收窄 |
| v1.21 | 2026-11-19 | §6.4 **行级落库**：退领/退库 Mapper 优先行货位；盘点/损益/领用/退领镜像门禁与 Mapper 同口径；FE 禁「库房级」占位、备注末栏 |
| v1.22 | 2026-11-19 | §6.2 **发药展示**：门诊/住院 slip 与库存弹窗空货位不写「库房级」，有货位才显名 |
| v1.23 | 2026-11-19 | §8 **文档闭环**：AS/AS-SDD/DM/DM-SDD 全量回写 v1.21/v1.22 口径（`v2026.11.19-loc`） |
