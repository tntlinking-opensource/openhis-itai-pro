# AS-EINV-CMP-001 · 博思补偿

> **应用服务编号**：AS-EINV-CMP-001

| 项 | 值 |
|----|-----|
| 实现类 | `EinvoiceBossCompensationAppService` |
| 模块 | `zxplat-module-einvoice-boss` |
| 开关 | `zxplat.modules.einvoice-boss.enabled` |

## 职责

编排博思电子票据「待补偿」能力：角标统计、工作台列表、重新入队/立即开具/按 busNo 查票及批量操作。

## 公开方法（与代码对齐）

| 方法 | 说明 |
|------|------|
| `getPendingCompensationStats` | 角标/铃铛轻量统计；**禁止**为角标逐张 `loadForInvoice` |
| `getPendingCount` | 兼容旧接口；复用轻量统计的 `pendingCount` |
| `listPendingCompensation` | 工作台明细（含摘要）；允许完整 hydrate |
| `compensateRequeue` | 单票重新入队 |
| `issueNow` | 单票立即同步开具 |
| `recoverByBusNo` | 按 busNo 查票补偿 |
| `batchCompensateRequeue` | 批量重新入队 |
| `batchIssueNow` | 批量立即开具 |

## 详细设计编号

`SDD-EINV-CMP-001`

## 变更记录

| 日期 | 说明 |
|------|------|
| 2026-11-30 | 模式 B：`getPendingCompensationStats` 改为 `BossCompensationQuerySupport#loadCompensationStats` 轻量路径 |
