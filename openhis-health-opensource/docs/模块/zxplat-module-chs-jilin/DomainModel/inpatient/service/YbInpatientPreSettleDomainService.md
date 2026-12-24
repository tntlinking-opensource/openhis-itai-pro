---
doc_type: type_card
---

# YbInpatientPreSettleDomainService

| 项 | 值 |
|----|-----|
| 源码 | `com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientPreSettleDomainService` |
| 路径 | `zxplat-plugin/zxplat-module-chs-jilin/module-chs-jilin-domain/src/main/java/com/zxplat/plugin/chs/domain/inpatient/service/YbInpatientPreSettleDomainService.java` |
| 分层 | service |


## 关键写方法

| 方法 | 说明 |
|------|------|
| `saveActiveFrom2303` | |
| `requireForConfirm` | |
| `markSettledAndSave` | |
| `markRevokedAndSave` | |
| `markCancelledAndSave` | |
| `cancelActivePreSettlesForDraft` | |
| `cancelActivePreSettlesForEncounter` | 同就诊历史 ACTIVE 一律取消 |
| `refreshActiveFrom2303` | 换号后用 2303 刷新 ACTIVE 快照 |
| `alignMdtrtIdAndSave` | 仅对齐 ACTIVE 快照 `mdtrt_id`（确认结算前纠偏） |
| `findById` | |
| `findOptionalByIdAndTenant` | |
| `findLatestByPaymentDraftId` | |

## 说明

（L1 类型卡；与 domain 源码同路径。Mode B 迁移自动生成，细节见聚合 DM。）

## 导航

- **领域索引**：[说明.md](../../说明.md)
