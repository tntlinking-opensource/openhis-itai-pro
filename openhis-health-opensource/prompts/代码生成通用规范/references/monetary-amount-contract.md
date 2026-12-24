# 金钱金额契约（BR-MON-001 / BR-MON-PKG-001）

> 与代码真源对齐：`MonetaryAmountSupport`、`ChargeItemAmountScaleConstants`、`PackageUnitPriceScaleGate`、  
> `ChargeItemPackageUnitRatioSupport`、`OrderChargePricingAssembler`。  
> 本文件为成码契约摘要；领域细则仍以 DM-ADM-010 / DM-MED-001 §9.3、  
> `docs/领域/专题/设计决策/DD-报表中心-进售价口径与开立科室-2026-08.md` 为准。  
> **改写价 / 报表进售价前必读本文件**；与成码冲突时以本契约 + DD 收敛后的条文为准。

## 1. 刻度总表

| 语义 | 刻度 | 舍入 | 入口示例 |
|------|------|------|----------|
| 售价单价 / 售价行额 / 支付·发票合计 | **2 位** | HALF_UP | 目录 SALE/LIMIT、批号 `LOT_NUMBER_PRICE`、收费 `unit_price`/`total_price`、折后应收 |
| 进价单价（西药/中成药/外购/耗材） | **2 位** | HALF_UP | 目录 PURCHASE、批号 `LOT_NUMBER_COST` |
| 进价单价（中药饮片 `category=4`） | **3 位** | 展示/导出 DOWN；维护闸 ≤3 | 目录采购参考价、批号进价 |
| 进/售**行额终态**（包装锚算完后） | **2 位** | HALF_UP | 收费落库 `total_price`；报表行进价（非中药饮片） |
| 中药饮片进价行额 / 药品进价窗合计 | **3 位** | HALF_UP | `scalePurchaseSettle` / `sumThenPurchaseSettle`（西药第三位为 0） |
| 行级中间量 / 库 `numeric(19,6)` | **6 位** | HALF_UP | `scaleCalc`；**不得**作为收费售价落库终态 |
| 报表明细导出「售价总价」可加总列 | **2 位** | 先 `scaleSettle` 再按最大余数对齐 `sumThenSettle` | `MonetaryAmountSupport#alignSettledLinesToSumThenSettle`；Excel SUM=权威合计；**禁止**为对账改写 6 位长尾 |

## 2. 维护闸（写价拒绝超位，不拒绝除不尽）

- **售价**：录入/落库前有效小数位 ≤2（`PackageUnitPriceScaleGate` / `normalizeDefinitionPriceValue`）。
- **进价**：非中药 ≤2；中药 ≤3。
- **禁止**：因「包装售价÷包装比不能整除到两位」拒绝目录、进货、期初或结算。
- **中药进货/期初核心**：`LOT_NUMBER_COST` 可三位；`LOT_NUMBER_PRICE` **禁止**写三位——占位先 HALF_UP 到 2 位，产品加价切面再按品规 `default_markup_rate` 覆盖（两位；空或 ≤1 不加价）。

## 3. 包装锚行额（BR-MON-PKG-001）——写账单与报表共用

### 3.1 公式（进价、售价同一套）

定价表 / 批号价一律是**每包装单位价**（系统不存拆零进/售价）。

按操作单位分支：

1. **操作单位 = 包装单位**：`行额 = 包装价 × 包装数量`
2. **操作单位 = 拆零（或按拆零量解释）**：  
   `行额 = 整包数 × 包装价 + (包装价 × 余量) / ratio`（零头**单步**线性）  
   即口语：**整盒×盒价 + 余片×(盒价÷包装比)**
3. 对**行额**再 HALF_UP 到终态刻度（售价 / 非中药进价 → **2**；中药饮片进价 → **3**）

### 3.2 硬性禁止

| 禁止 | 说明 |
|------|------|
| **拆零单价先舍入再 × 全量** | 禁止 `scaleSaleUnitPrice(包装价/ratio)` 或槽上已 2 位拆零售价，再 `lineTotal(拆零售价, 全量)` 作为**行额主导路径** |
| **用展示拆零单价算行额** | `toSplitUnitDisplayPrice` / `toAlignedPurchaseDisplayUnitPrice` **仅展示**；禁止再 × 数量 |
| **不判单位裸乘** | 禁止对药耗一律 `lineTotal(LOT_NUMBER_COST\|PRICE, quantity)` 不判 `quantity_unit` / `unitCode` vs `packageUnitCode` |
| **写读两套公式** | 开立写 `ChargeItem.total_price` 与报表重算进价 / 白名单售价回落，必须同构包装锚 |

### 3.3 写路径 vs 读路径

| 路径 | 锚价 | 行额真源 | 落库/出参 |
|------|------|----------|-----------|
| **写收费售价** | 目录/批号包装 `price_value` | 同 §3.1；实现须与 `ChargeItemPackageUnitRatioSupport#computePurchaseLineAmount` **同构**（可直接复用） | `unit_price`：与开立单位对齐的 **2 位展示单价**（可来自槽价）；`total_price`：**包装锚行额**再 `scaleSaleLineAmount`，**禁止**用展示单价 × 数量主导 |
| **报表进价** | 批号 `LOT_NUMBER_COST`（同批号调价回放） | `computePurchaseLineAmount` | 行展示可对齐操作单位；行额禁止展示单价×量 |
| **报表售价** | 优先账单 `total_price` | 不另算（写对了自然齐） | 仅日结/住院发药账单缺失白名单可回落批号售价，回落时同样包装锚 |

### 3.4 实现入口

| 类 | 职责 |
|----|------|
| `MonetaryAmountSupport#computeSplitQuantityLineTotal` | 拆零量 + 包装价 → 满包+零头（6 位中间） |
| `MonetaryAmountSupport#lineTotal` | 包装价 × 包装数量（或无包装比退化） |
| `ChargeItemPackageUnitRatioSupport#computePurchaseLineAmount` | 按操作单位分支；**进/售行额公式共用**（方法名含 Purchase 为历史，售价写路径亦可调） |
| `ChargeItemPackageUnitRatioSupport#isQuantityInPackageUnit` | 操作单位是否包装 |
| `OrderChargePricingAssembler` | 开立/执行写 `ChargeItem`：**行额走包装锚**，单价 2 位仅展示 |
| `HistoricalChargeItemPurchasePriceSupport` | 报表进价单价 + 委托行额；须传产品 Map，禁止无产品时假定拆零量进报表 |
| `SettlementFeeUnitConvertSupport`（chs-jilin / chs-tongliao） | 2204/2301：**权威行额** → 反推 6 位 `pric`；见 **§3.5** |

### 3.5 医保费用上传（2204/2301）——与账单同额，禁止再算一遍错

院内 `ChargeItem.total_price` 已是 BR-MON-PKG-001 权威行额（如盒 7.75、14 片开 7 → **3.88**）。上传侧：

| 必须 | 说明 |
|------|------|
| **`det_item_fee_sumamt` = 权威行额** | 入参须带 `chargeLineTotal`（slice/`totalPrice`）；`sumamtOr` 优先对齐后的 det |
| **`pric` 反推 6 位** | `pric = det ÷ \|cnt\|`（HALF_UP 到 6 位），使 `round(pric×cnt, 2) = det` |
| **chs-jilin 与 chs-tongliao 同口径** | 禁止只修一省；「已是计价/拆零单位」分支同样走权威行额，不得 `scale(unit)×qty` |

| 禁止 | 反例（右佐匹克隆 7 片） |
|------|-------------------------|
| 用已舍入展示单价 × 数量当上传行额 | `0.55 × 7 = 3.85`，与院内 **3.88** 差 0.03 |
| 无 `chargeLineTotal` 时默认信任 `unit_price` 主导 det | 旧通辽 `scaledAsIs` → `syncSumamt(unit×qty)` 盖掉 slice 正确总额 |
| 仅靠 `retail_upload_diff_amt` 记账掩盖分差 | 分差字段是审计，不是修复 |

## 4. 收费 / 结算消化（除不尽）

- 医生站槽价：拆零槽可写 2 位**展示**单价；**不得**用该槽价主导算收费行额。
- 支付/医保勾稽：结算合计 2 位；长尾不得进入收费事实。
- **2204/2301**：行额以院内 `total_price` 为准；禁止上传侧用展示拆零价再乘数量「重算」出分差。

## 5. 关键类（速查）

| 类 | 职责 |
|----|------|
| `MonetaryAmountSupport` | 刻度/校验/行额/合计 |
| `PackageUnitPriceScaleGate` | 目录/进货/期初维护位数闸 |
| `OrderChargePricingAssembler` | 开立写收费：展示单价 2 位 + **包装锚行额** 2 位 |
| `ChargeItemPackageUnitRatioSupport` | 报表/日结/写价共用包装锚行额 |
| `ChargeItemDefinitionDomainService#toEntity` | 定价行落库归一 |
| `SettlementFeeUnitConvertSupport` | 医保 2204/2301：权威行额 → 6 位 `pric`（jilin/tongliao 同口径） |

## 6. 成码自检（改价 / 医保上传相关 PR）

- [ ] 新增/修改的行额是否先判包装 vs 拆零，再满包+零头？
- [ ] 是否出现 `scaleSaleUnitPrice` / 槽拆零售价之后直接 `lineTotal(..., quantity)` 算药耗行额？
- [ ] 写 `total_price` 与读侧 `computePurchaseLineAmount` 是否同例可对拍？
- [ ] 展示拆零单价路径是否保证未再乘数量？
- [ ] 改 `SettlementFeeUnitConvertSupport` / 2204·2301 Loader 时：是否传入 `chargeLineTotal`？「已是计价单位」是否仍禁止 `unit×qty`？jilin/tongliao 是否同步？
- [ ] 是否有回归用例：展示单价 0.55、权威总额 3.88 → 上传 det=**3.88**、pric≈**0.554286**？
