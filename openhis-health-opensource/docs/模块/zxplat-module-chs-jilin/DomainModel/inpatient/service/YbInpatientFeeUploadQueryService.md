---
doc_type: type_card
---

# YbInpatientFeeUploadQueryService

| 项 | 值 |
|----|-----|
| 源码 | `com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadQueryService` |
| 路径 | `zxplat-plugin/zxplat-module-chs-jilin/module-chs-jilin-domain/src/main/java/com/zxplat/plugin/chs/domain/inpatient/service/YbInpatientFeeUploadQueryService.java` |
| 分层 | service |


## 公开读方法

| 方法 | 说明 |
|------|------|
| `findOptionalByChargeItemId` | 按收费项取首条未软删上传行 |
| `listByChargeItemId` | 列出收费项下全部未软删上传行 |
| `mapFeedetlSnByEncounterId` | **按就诊一次** `charge_item_id → feedetl_sn` 粘性映射（含 `REVOKED`）；展开装载主路径，禁止再扫子账单树 |
| `mapFeedetlSnByChargeItemIds` | 已知子账单 id 的窄查粘性；小集合补用 |
| `isUploadedFeedetl` | 流水是否仍为 `UPLOADED` |
| `listUploadedByEncounter` | 就诊下全部 `UPLOADED` 行 |

## 说明

（L1 类型卡；与 domain 源码同路径。Mode B 迁移自动生成，细节见聚合 DM。）

> **粘性映射（2026-12-06）**：装载主路径用 `mapFeedetlSnByEncounterId`（单次按就诊），装入 `PackageExpandBatchContext`；禁止套餐子项按无序 list 重编号，亦禁止展开前再扫子账单树 + 大 IN。

## 导航

- **领域索引**：[说明.md](../../说明.md)
