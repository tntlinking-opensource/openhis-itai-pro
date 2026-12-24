---
name: zxplat-report-口径一致性
description: >-
  报表单页内列表/汇总/页脚合计/导出必须同一命中集与金额口径；禁止导出翻页 copyQuery 丢过滤字段；
  禁止只对齐售价一列；支付头抹零须按就诊拆「优惠抹零」独立行，禁止怼进诊查费等普通项目；
  同步导出/目录导入行数上限统一走 ExportLimitConstants（导出 50000、导入 10000）。
  触发：改报表 AppService、费用明细/工作量/发药耗材/结算台账、copyPageQuery、copyQueryWithPaging、
  导出行加总≠合计、页脚与明细对不上、EXPORT_MAX_ROWS、IMPORT_MAX_ROWS、ExportLimitConstants、
  药品/耗材/诊疗目录导入导出、ReportExportSaleAmountAlignSupport、dialColumnSumToTarget、
  优惠抹零、优惠金额、实收金额。
---

# 报表口径一致性（单报表内硬门禁）

## 用户原意（verbatim）

> 单个报表单个报表之内不管是合计还是列表汇总明细还是导出肯定是口径是一样的要对都对要错都错这是最基本的所有报表都一样

> 你可以单拎出来一行专门是优惠的钱，不能融在正常显目里啊，一个患者比如有优惠抹零的那种单独拎出来，不是像这种的放在诊查费里

## 硬规则

1. **同一报表内**：列表行 / 汇总行 / 页脚合计 / 导出明细 / 导出末行合计 → **同一筛选、同一命中集、同一金额符号规则**。
2. **禁止**「页脚一套 SQL/链路，导出行另一套过滤」导致 Excel 行加总 ≠ 末行合计、或页面行加总 ≠ 页脚。
3. **导出翻页复制 Query**（`copyPageQuery` / `copyQueryWithPaging` / `copyLedgerQuery*`）：必须抄齐 **全部筛选 + Loader/Support 写入的 scope 字段**；缺一即口径分裂。
4. **截断例外**：触顶 `EXPORT_MAX_ROWS` 时可**不附**全窗合计行并打 `truncated=true`——这是防 OOM，不是允许两套口径；未截断时末行合计必须与导出行同命中集。
5. **导出金额列全对齐**：Excel 可见可加总金额列（至少 **售价、优惠、实收**）须使 **Σ 明细行 = 末行合计**。
6. **支付头抹零独立行（费用明细）**：页面金额/抹零仍不摊进收费行；导出时按**就诊**把「支付头优惠 − Σ 行折率优惠」拆成项目名 **「优惠抹零」** 的独立行（售价 0、优惠=差额、实收=−差额）。**禁止**用 `dialColumnSumToTarget` 把抹零怼进诊查费/耗材等普通项目行。售价长尾/分位对齐可继续用 Support，且拨挂须跳过「优惠抹零」行。
7. **行数上限统一（`ExportLimitConstants`）**：同步导出与目录批导**禁止**各业务再发明一套数字。
   - **导出** `ExportLimitConstants.EXPORT_MAX_ROWS = 50000`：报表 / 工作量 / 库存单据 / **药品·耗材·诊疗目录导出**等一律引用；触顶截断 + `truncated=true`。
   - **导入** `ExportLimitConstants.IMPORT_MAX_ROWS = 10000`：三类目录单文件有效行上限；模板下拉验证结束行用 `IMPORT_VALIDATION_END_ROW`（`4 + IMPORT_MAX_ROWS`）。
   - **禁止**页脚合计套用 `EXPORT_MAX_ROWS` 静默截断；**禁止**前端另写更小硬编码（财务审批等须与 50000 对齐）。
   - 打印全量 / 病案 CSV 等非本类 Excel 批导导出，不在本条强制范围内。

## 血泪案例（再犯即不合格）

| 报表 | 丢字段 / 错做法 | 现象 |
|------|-----------------|------|
| 门诊费用明细 | `allowedChargeItemStatusCodes` | 导出行只剩已结；合计仍含退费冲减 → 行加总多几百 |
| 门诊费用明细 | 只对齐售价、不处理优惠/实收 | 售价 Σ=合计，优惠/实收差一整笔抹零 |
| 门诊费用明细 | 把抹零拨进末条诊查费 | 5 元诊查费出现优惠 2696、实收 −2691 ——业务不可读 |
| 医技工作量耗材导出 | 漏抄 `deviceDispenseLocationOrganizationIds` | 选科后导出口径与页面分裂 |

## 改报表时强制自检

- [ ] `copy*` 是否抄齐筛选 + resolved/allowed/preload 字段
- [ ] 未截断导出：Σ 明细 = 末行 = 页面页脚（售价/优惠/实收都看，**禁止只看售价**）
- [ ] 费用明细：有支付头抹零时是否按就诊出现「优惠抹零」行；普通项目行金额是否未被污染
- [ ] 售价 `dialColumnSumToTarget` 是否排除「优惠抹零」行
- [ ] 触及 BR/IF 则回写 AS/SDD
- [ ] 新增/改导出或目录导入：是否引用 `ExportLimitConstants`（导出 50000 / 导入 10000），未私自写 3000/5000/10万

## 推荐写法

```java
// GOOD — 按就诊拆抹零独立行
for (block : blocks) {
    for (line : block.getLines()) {
        exportRows.add(mapper.toExportRowDto(line, block));
    }
    OutpatientFeeDetailExportRowDto gap =
        assembler.buildCashierDiscountGapExportRowIfPresent(block);
    if (gap != null) {
        exportRows.add(gap);
    }
}
alignDetailSaleAmounts(...);
dialColumnSumToTarget(..., sale, footerSale, row -> !"优惠抹零".equals(row.getProductName()));

// BAD — 把优惠/实收差额拨进最后一条诊查费
dialColumnSumToTarget(rows, ExportRow::getDiscountAmount, ...);
dialColumnSumToTarget(rows, ExportRow::getActualReceivedAmount, ...);
```

## 相关契约

- 门诊：**BR-OP-FDT-002 / 016 / 018**，`AS-OP-FIN-005` / `AS-RPT-008`
- 住院：**BR-RPT-IFD-014**，`AS-RPT-009`
- 工作量导出翻页：`AS-RPT-019` / `AS-RPT-002`
- 行数上限：`com.zxplat.domain.share.constants.ExportLimitConstants`；目录镜像 `Medication|Device|ServiceCatalogImportConstants`
