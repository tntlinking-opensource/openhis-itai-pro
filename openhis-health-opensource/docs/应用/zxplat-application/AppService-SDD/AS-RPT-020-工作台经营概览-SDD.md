# 工作台经营概览 · 应用服务详细设计（SDD）

> **编码**：AS-RPT-020-SDD · **版本**：v1.2 · **日期**：2026-12-15  
> **编排权威**：`AS-RPT-020-工作台经营概览.md`

---

## 1. 实现边界

| 项 | 内容 |
| --- | --- |
| **模块** | 工作台经营概览 |
| **边界** | 门诊/住院切换；今日结算人次+售价；近 N 日趋势；今日 `FEE_CATEGORY` 构成；纯读 |
| **严格对齐** | IF-RPT-WBO-01 |
| **HTTP** | `POST /api/app/workbenchOpsOverview/{methodName}` |

---

## 2. 代码结构

```text
.../application/report/workbenchops/
  service/WorkbenchOpsOverviewAppService.java
  request/LoadWorkbenchOpsOverviewRequest.java
  response/LoadWorkbenchOpsOverviewResponse.java
  dto/WorkbenchOpsTrendPointDto.java
  dto/WorkbenchOpsCompositionSliceDto.java
  mapper/WorkbenchOpsOverviewMapper.java
  mapper/WorkbenchOpsOverviewMapperImpl.java
  support/WorkbenchOpsOverviewQuerySupport.java

.../application/report/feedetail/dto/FeeDetailDailySettlementBucketDto.java
.../application/report/feedetail/support/FeeDetailReportFinTypeSummaryAssembler.java
  # assembleDailySettlementBuckets / summarizeSettlementWindow
```

### 2.2 依赖注入

| 依赖 | 用途 |
| --- | --- |
| `CurrentOperatorResolver` | 登录 Gate |
| `WorkbenchOpsOverviewQuerySupport` | 日窗、scope、按日切片 |
| `FeeDetailReportFinTypeSummaryAssembler` | 按日结算桶；今日 FEE_CATEGORY |
| `WorkbenchOpsOverviewMapper` | Response |
| Support 内：`OutpatientFeeDetailLoader` / `InpatientFeeDetailReportQuerySupport` / `ChargeItemQueryService` | 费用明细装载 |

### 2.3 领域方法白名单（复用，无新增 Domain public）

| 服务 | 方法 | IF |
| --- | --- | --- |
| `ChargeItemQueryService` | `listOutpatientFeeDetailChargeRows` | 01 |
| （应用）`OutpatientFeeDetailLoader#prepareOutpatientFeeDetailSummarizeScopesFromChargeBill` | 01 |
| （应用）`InpatientFeeDetailReportQuerySupport#prepareInpatientFeeDetailSummarizeScopesFromChargeBill` | 01 |

---

## 3. IF-RPT-WBO-01 `loadWorkbenchOpsOverview`

| 项 | 内容 |
| --- | --- |
| **HTTP** | `POST /api/app/workbenchOpsOverview/loadWorkbenchOpsOverview` |
| **Request** | `encounterScope`（必填 OUTPATIENT/INPATIENT）；`dateFrom`/`dateTo`（必填，前端组装；闭区间 ≤31 日） |
| **Response** | `encounterScope`；`dateFrom`/`dateTo`；`todayVolume`；`todayIncome`（元）；`volumeTrend[]`/`incomeTrend[]`（`bizDate`/`label`/`value`）；`composition[]`（`categoryCode`/`categoryName`/`saleAmount`） |
| **编排序列** | 1 Gate 登录 → 2 规范化范围 → 3 校验前端日窗 → 4 prepare 费用明细 scope → 5 list 候选行 → 6 assembleDailySettlementBuckets → 7 切止日行 assembleSummaryRows(FEE_CATEGORY, includePurchase=false) → 8 Mapper |
| **异常** | EX-RPT-WBO-101/102/103 |

---

## 6. NFR

| 项 | 落点 |
| --- | --- |
| 硬窗 | `WorkbenchOpsOverviewQuerySupport` 闭区间最长 31 日（拒绝超长，不截断、不算默认窗） |
| 禁止按日 N 次查库 | `assembleDailySettlementBuckets` 一次扫行 |
| 构成跳过进价 | `assembleSummaryRows(..., includePurchase=false)` |

---

## 9. 变更记录

| 版本 | 日期 | 说明 |
| --- | --- | --- |
| v1.2 | 2026-12-15 | 删除独立常量类；异常码就地字符串，硬窗落 QuerySupport |
| v1.1 | 2026-12-15 | Request 改为前端 `dateFrom`/`dateTo`；安全闸 31 日 |
| v1.0 | 2026-12-15 | 首版；代码先行回写 |
