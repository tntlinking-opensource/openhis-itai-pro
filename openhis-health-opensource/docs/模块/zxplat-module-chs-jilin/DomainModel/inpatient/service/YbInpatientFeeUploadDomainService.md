---
doc_type: type_card
---

# YbInpatientFeeUploadDomainService

| 项 | 值 |
|----|-----|
| 源码 | `com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadDomainService` |
| 路径 | `zxplat-plugin/zxplat-module-chs-jilin/module-chs-jilin-domain/src/main/java/com/zxplat/plugin/chs/domain/inpatient/service/YbInpatientFeeUploadDomainService.java` |
| 分层 | service |


## 关键写方法

| 方法 | 说明 |
|------|------|
| `persistFrom2301` | 2301 成功后 upsert；**优先按 `charge_item_id` 复用**；软删/换号只记待腾 UK，**仅即将 INSERT 时 flush 一次**+按流水重查（粘性命中整批多为 UPDATE、零中途 flush）；`REQUIRES_NEW` |
| `save` | 单行持久化 |
| `markSettledByPreSettle` | 正式结算后按预结算快照标 SETTLED |
| `markSettleRevokedByPreSettle` | 2305 后按预结算快照标 REVOKED |
| `markRevokedByChargeItemIds` | 换 mdtrt 等场景按收费项标 REVOKED；`REQUIRES_NEW` |
| `markRevokedByUploads` | **2302 出站成功后**按 `feedetl_sn` 重载并标 REVOKED；`REQUIRES_NEW`（与 `persistFrom2301` 同口径，防 2303 失败回滚吞掉孤儿清扫结果） |
| `markRevokedUploadedByFeedetlSns` | 2303 幽灵自愈：仅本地按流水标 REVOKED；`REQUIRES_NEW`，不出站 2302 |
| `markAllUploadedRevokedByEncounter` | 平台 `2302(0000)` 全撤后：就诊下全部 UPLOADED→REVOKED；`REQUIRES_NEW`，供全量重传 |

## 说明

（L1 类型卡；与 domain 源码同路径。Mode B 迁移自动生成，细节见聚合 DM。）

> **编排约定（2026-11-09 Mode B）**：`IpInpatientPreSettleOrchestrator` 仅在「本地已有 UPLOADED 且指纹不一致」或 2303 明细≠医疗费时出站 `2302(0000)` 并调本方法；**本地尚无 UPLOADED 的首传不预清**。平台已空文案由 `ChsFeeRevokeAbsentSemantics` 幂等放行。

> **落库约定（2026-11-13）**：现网 `uk_yb_ip_fee_upload_charge_item` 一行一收费项；`persistFrom2301` 不得仅按 `feedetl_sn` 改写 `charge_item_id`。全撤后套餐子项 `{父}.{序号}` 重排时，复用收费项行并更新流水；冲突的已撤流水壳软删。通辽模块仍为「子项共用父 `charge_item_id`、按流水多行」，口径不同，勿照搬本改动。

> **流水粘性（2026-12-06 Mode B）**：展开侧用 `mapFeedetlSnByEncounterId` 一次按就诊预取；子账单已有未软删上传行则复用 `feedetl_sn`；无历史按子账单 `id` 升序分配。落库侧延迟 flush：仅 INSERT 前刷一次。根因：全撤重传重编号 + flush 序撞 `uk_yb_ip_fee_upload_feedetl`；性能：禁止逐行 flush / 展开前子树大 IN。

## 导航

- **领域索引**：[说明.md](../../说明.md)
