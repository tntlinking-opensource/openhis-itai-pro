# GAP-EXE-011 执行写批后粘住旧批号导致汇总核发同批不足

> **问题类型**：库存预占口径 / 批号粘滞
> **严重度**：中危（偏流程/运维）
> **影响范围**：住院汇总领药 + 汇总发药
> **优先级**：P1
> **状态**：**已实施**（2026-10-30）
> **父文档**：[SYS-IMP-001](../01-并发双写与条件更新/SYS-IMP-001-护士站执行与发药并发防超发.md)
> **关联 IF/BR**：IF-IP-EXE-02；IF-IP-SUM-04；IF-IPS-03；BR-IP-SUM-021；BR-IPS-015；GAP-EXE-001/003

---

## 1. 问题描述

护士执行 FIFO 写入 `lot_number` 后，他单核发可能已扣减同批账面；本单发放行仍粘住旧批号进入 `SUMMARIZED`，汇总核发时同批「物理 − 预占」不足而失败（如批号 10 行待发、账面仅剩 9）。

## 2. 发生场景

同品多批 FEFO 近效批先被执行钉批；跨日/跨单陆续 `PREPARATION`；中间其它 MSO/逐患者发药完成扣库；护士汇总后药房核发触发 `assertSufficientForMedicationDispenseGivenReserve`。

## 3. 根因分析

1. **写批号（IF-IP-EXE-02）**：库位级预占 + FEFO，**无**与核发同口径的「同批物理 − 同批预占」硬门禁。
2. **汇总（IF-IP-SUM-04）**：只推进 `SUMMARIZED`，**不**改批号、**不**再验同批净可用。
3. **核发（IF-IPS-03 / GAP-EXE-003）**：同批门禁正确，但此时批号已粘死，只能失败。

「目录/签发侧补 SUMMARIZED 预减」不能消除**已写死批号**在扣库后的粘滞。

## 4. 业务影响

汇总核发失败、需人工改批或补库存；与 GAP-EXE-001/003 叠加时运维成本高。

## 5. 修改方案

1. 领域：`MedicationDispense#rebindLotNumber` + `MedicationDispenseDomainService#rebindPendingDispenseLotNumbers`（仅 `PREPARATION`/`SUMMARIZED`）。
2. 应用：`MedicationDispenseLotReconcileSupport#reconcileLotNumbersForPendingDispenses`——按同批物理 − 他单同批预占（排除本批 id）FEFO 重绑；原批仍够则保留。
3. 挂接：
   - IF-IP-SUM-04 `createMedicationSummary`：汇总写状态前对账；
   - IF-IPS-03 `dispenseSummaryMedications`：库存 Gate / 扣库前再对账（安全网）。
4. 预占查询：`sumDispenseExeReserveQuantityInSplitUnit` 支持排除多行主键。

## 6. 涉及代码

- `MedicationDispense.java` / `MedicationDispenseDomainService.java` / `RebindPendingDispenseLotNumbersCommand.java`
- `MedicationDispenseQueryService#sumDispenseExeReserveQuantityInSplitUnit`（集合排除）
- `MedicationDispenseLotReconcileSupport.java`
- `NurseStationDispenseSummaryAppService#createMedicationSummary`
- `InpatientPharmacySummaryDispenseAppService#dispenseSummaryMedications`

## 7. 验收用例

- 同批账面 9，本单 10 行各 1 瓶已钉该批、同品另有近效/次近效批足够 → 汇总或核发前自动改绑多余行到他批，核发成功。
- 全库同品净可用仍不足 → 仍报库存不足（与核发 Gate 同族）。
- 原批仍够 → 不改批号。

## 8. 修订记录

| 版本 | 日期 | 说明 |
| --- | --- | --- |
| v1.0 | 2026-10-30 | 国基 MSO 同批超分现场问题拆单；对账重绑已实施 |
