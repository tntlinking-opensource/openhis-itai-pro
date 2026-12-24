---
doc_type: type_card
---

# CatalogNoticeTodoDomainService

| 项 | 值 |
|----|-----|
| 源码 | `com.zxplat.plugin.chs.domain.notice.service.CatalogNoticeTodoDomainService` |
| 路径 | `zxplat-plugin/zxplat-module-chs-jilin/module-chs-jilin-domain/src/main/java/com/zxplat/plugin/chs/domain/notice/service/CatalogNoticeTodoDomainService.java` |
| 分层 | service |


## 关键写方法

| 方法 | 说明 |
|------|------|
| `closeTodo` | 人工关闭 OPEN（BR-06） |
| `upsertOpenTodo` | 合规 upsert；同 line 去重（BR-13） |
| `closeDuplicateOpenStopTodos` | 关闭同 line 多条 OPEN |
| `closeOrphanOpenStopTodos` | 关闭不在应催办集合的 OPEN STOP |
| `closeLegacyOpenStopTodosWithoutLine` | 关闭无 line_id 历史合并待办 |
| `countOpenStopTodos` | OPEN STOP 计数 |

## 说明

L1 类型卡。契约真源：DM-CHS-CAT-005 INV-6/7、BR-13。

## 导航

- **领域索引**：[说明.md](../../说明.md)
