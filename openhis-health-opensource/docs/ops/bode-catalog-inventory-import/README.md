# 博德医院 · 药典 + 西药房库存 + 追溯码主档 导入操作包

以后博德（`zxplat-pro` @ `192.168.38.23`）若再做「清目录重导 + 按旧编码挂库存」，按本文执行。  
**口径硬规则：一切以院内旧编码为准；旧编码不同即不同药典，禁止同名同规格兜底挂靠。**

## 0. 前置

| 项 | 值（本次） |
|---|---|
| 库 | `192.168.38.23:5432` / `zxplat-pro` / `postgres` |
| 机构 | `322663105141149696` |
| 西药房 location | `373385253092331520` |
| 登录（目录 API） | `admin` / `Admin@123456` |
| Node 依赖 | 本机临时：`%TEMP%\xlsx-tmp\node_modules\xlsx`、`%TEMP%\pg-tmp\node_modules\pg` |

准备两份 Excel（路径可变，脚本用环境变量传入）：

1. **药品目录**：须为导入模板 **v1.3**（指纹校验）；商品名空→药品名；本位码→69码；蒙/藏→民族药类型；价取库存最新批，无则 0。
2. **药品库存**：含编码/数量/批号/大小包装价/供货厂商/追溯码等。

PowerShell 公共环境：

```powershell
$env:X = ((Join-Path $env:TEMP 'xlsx-tmp\node_modules\xlsx') -replace '\\','/')
$env:P = ((Join-Path $env:TEMP 'pg-tmp\node_modules\pg') -replace '\\','/')
# 可选覆盖
# $env:BODE_CATALOG_XLSX = 'D:\path\药品目录导入模板_v1.3_博德待导.xlsx'
# $env:BODE_INVENTORY_XLSX = 'D:\path\副本2026.12.10药品库存.xlsx'
# $env:BODE_LOCATION_ID = '373385253092331520'
```

无 xlsx/pg 时先装到临时目录：

```powershell
npm i xlsx --prefix "$env:TEMP\xlsx-tmp"
npm i pg --prefix "$env:TEMP\pg-tmp"
```

## 1. 目录

1. 确认院方已清药品目录（或接受「库内同键跳过」）。
2. 用接口导入 v1.3 目录文件（`/api/app/medicationCatalog/...` 异步导入）。
3. **补建被「名+厂+规格」判重跳过的旧编码行**（产品导入键不含「仅旧编码不同」）：

```powershell
node .\docs\ops\bode-catalog-inventory-import\scripts\01-fix-missing-catalog-by-legacy.js
```

脚本会按旧编码克隆同名同规格模板建独立药典，并写 PURCHASE/SALE。

## 2. 库存（西药房）

1. 跳过 Excel 中无药典可挂的编码（本次：`YP230836/841/834/838/835` 共 5 个）。
2. 同品同库同批同供应商 **合并数量**；批号进/售价用 **包装数量加权均价**（保住 Excel 行金额合计，禁止「最新价×总数量」丢价值）。
3. 数量按库存单位权威，支持复合数量（如 `1盒34支`）；单位优先库存侧。

```powershell
node .\docs\ops\bode-catalog-inventory-import\scripts\02-load-inventory-merge.js
```

## 3. 追溯码主档（必做）

库存行上的 `trace_no` 只是业务串；**发药要用 `cus_trace_number` 主档**。  
在库存写入后执行：

```powershell
node .\docs\ops\bode-catalog-inventory-import\scripts\03-load-trace-masters-from-inventory.js
node .\docs\ops\bode-catalog-inventory-import\scripts\03b-dedupe-shared-trace-on-inventory.js
node .\docs\ops\bode-catalog-inventory-import\scripts\04-verify-trace-masters.js
```

- 从西药房已落库库存行读码，建主档 + `HOSPITAL_IO/IN`（`operation_type=PHARMACY_OPENING`）。
- 分摊对齐产品期初：前填；幂等跳过已存在码。
- `03b`：源 Excel 同码挂两品时，库存串只保留主档所属品批，其它行剔除该码。

## 4. 核对（交付前硬门禁）

```powershell
node .\docs\ops\bode-catalog-inventory-import\scripts\05-verify-catalog-inventory-value.js
node .\docs\ops\bode-catalog-inventory-import\scripts\99-full-self-check.js
```

`99` **必须 exit 0** 才算完成；任一项失败禁止交付。

关注：

| 检查 | 期望 |
|---|---|
| 目录旧编码 | Excel 每条旧编码各有一条药典 |
| 库存行/数量 | 合并组全命中，数量一致 |
| 库存价值 | 进价/售价合计 = Excel「包装数量×大包装单价」行累加 |
| 追溯码 | 库存上每个码都有主档且 `IN_HOSPITAL` |
| 无库存药典 | 允许（目录可多于库存） |

界面「本页进价/售价合计」若分页，**不等于**全库；以脚本全量价值为准。

## 5. 本次落地摘要（2026-12-10）

| 项 | 结果 |
|---|---|
| 药典 | 1811（含原先被判重跳过的 39 条按旧编码补建） |
| 西药房库存行 | 427（Excel 435 行跳过 5 码后合并） |
| 有库存药典 | 402；无库存药典 1409 |
| 库存价值 | 进价 79820.32925 / 售价 119256.888333（与 Excel 对齐） |
| 追溯码 | 库存带码 423 行 / 唯一码 5035；主档 5035；`HOSPITAL_IO IN` bus=`BODE-TRACE-OPEN-20261210` |
| 同码脏数据 | 源表同码挂两品已用 `03b` 清理：主档留在缓释胶囊批，片剂库存串已剔除该码 |

## 6. 脚本清单

| 脚本 | 作用 |
|---|---|
| `scripts/01-fix-missing-catalog-by-legacy.js` | 补建被判重跳过的旧编码药典 |
| `scripts/02-load-inventory-merge.js` | 西药房库存+批号价（合并/加权均价/只认旧编码） |
| `scripts/03-load-trace-masters-from-inventory.js` | 从库存 `trace_no` 建主档+IN 流水 |
| `scripts/03b-dedupe-shared-trace-on-inventory.js` | 同码多品：库存串只留主档所属行 |
| `scripts/04-verify-trace-masters.js` | 追溯码主档覆盖核对 |
| `scripts/05-verify-catalog-inventory-value.js` | 目录/库存/价值摘要 |
| `scripts/99-full-self-check.js` | **交付硬门禁**（目录/库存价值/追溯码） |

## 7. 注意

- **不要改 framework 判重**（名+厂+规格）除非产品明确二次同意；院点重导用 `01` 补旧编码。
- 脚本直连库，仅用于迁移/期初；生产业务仍走应用服务。
- 源 Excel、生成的 v1.3 待导文件请自行归档到院点资料目录（当前 `docs/` 下原 Excel 可能已不在，重导前先放好路径并设 `BODE_*_XLSX`）。
- 库存写完后**必须再跑 `03`**，否则发药侧 `filterTraceCodesWithMasterRecord` 会当无主档。
