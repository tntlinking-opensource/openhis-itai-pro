# SDD-EINV-CMP-001 · 博思补偿 详细设计

> **详细设计编号**：SDD-EINV-CMP-001  
> **应用服务编号**：AS-EINV-CMP-001

## 1. 范围

对应 `EinvoiceBossCompensationAppService` 与支撑类 `BossCompensationQuerySupport`。

## 2. 流程要点

### 2.1 `getPendingCompensationStats`（角标轻量路径）

1. **Gate**：只读；不入队、不开票。  
2. **Pre**：`collectCandidateInvoiceIds` 汇总 orphan DRAFT / 超时 DRAFT / FAILED·PENDING 任务（FAILED/PENDING **分页翻找直至凑满** `scanLimit`，语义对齐旧版全表遍历到 Set 满）；批量 `findByInvoiceIdInAndIsDeletedFalse`；`loadClassifyFacts` 仅装载 `invoiceId`/`invoiceStatus`/`billDateTime`（锚点与完整快照一致：支付账单日 → 支付创建时间 → 票据创建时间）。  
3. **Asm**：`BossCompensationClassifier.classify` 逐候选分类后汇总 `pending/lost/amount/failed/stale` 与 `scanTruncated`。  
4. **禁令**：本路径禁止调用 `loadForInvoice`（避免患者/就诊/明细/医保 N+1）。

### 2.2 `listPendingCompensation`（工作台明细）

1. 同源候选集合；对每张票 `loadForInvoice` + 任务 + 单据组装行（仅进页触发）。  
2. 内存筛选后分页切片；摘要可用 `toStats(rows)`。

### 2.3 写操作

`compensateRequeue` / `issueNow` / `recoverByBusNo` / 批量方法：委托 `EinvoiceBossIssueService`（既有行为，本轮未改契约）。

## 3. 变更记录

| 日期 | 说明 |
|------|------|
| 2026-11-30 | 代码先行回写：拆分角标轻量统计与列表完整 hydrate；候选 FAILED/PENDING 分页；orphan 草稿批量判无任务 |
