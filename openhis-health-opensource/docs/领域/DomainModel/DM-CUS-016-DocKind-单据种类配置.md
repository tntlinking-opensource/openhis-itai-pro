# DM-CUS-016 DocKind 单据种类配置

> **限界上下文**：本地扩展 · 单据种类  
> **聚合类型**：实体聚合（单表 `cus_kind_def_org`）  
> **版本**：v2.0 · **日期**：2026-11-29  
> **代码模块**：`zxplat-domain` `document/dockind` + `zxplat-application` `basic/dockind`  
> **Flyway**：`V102__doc_kind_def.sql`（初建）→ `V103__cus_kind_def_org.sql`（单表化）  
> **替代**：原 DM-DOC-002（`doc_kind_def` + `doc_kind_def_org`）  
> **对应 AS**：AS-BAS-CFG-002

## 1. 概述

一行表示某组织（通常为医院根）启用的一种护理单据种类：

- `doc_kind_code`：与业务 `doc_kind` / `NursingDocKindEnum` 一致（配置页只读）  
- `label`：表单名称（必填；下拉展示）  
- `ui_key`：前端注册钥匙（非 Vue 路径）  
- `enabled` / `is_default` / `sort_no`：启用、默认、排序  

写入：表单生成链路新建；配置页仅编辑/启停。平台定义表已删除。

## 2. 表结构要点

| 列 | 说明 |
| --- | --- |
| `org_id` | `adm_organization.id` |
| `doc_kind_code` | 种类编码 |
| `label` | 表单名称 NOT NULL |
| `ui_key` | 可空 |
| UK | `(tenant_id, org_id, doc_kind_code)` 未删唯一 |
| INDEX | `(tenant_id, org_id, enabled, sort_no)` init |

## 3. 写侧方法白名单（`DocKindDomainService`）

| 方法 | 说明 |
| --- | --- |
| `upsertOrgEnablement` | 新建：枚举白名单 + 表单名称；更新：锁定 `docKindCode` |
| `setOrgEnablementEnabled` | 启停；false 不进入 options |

设默认时清同组织其它 `isDefault`。首期不发领域事件。

## 4. 读侧方法白名单（`DocKindQueryService`）

| 方法 | 说明 |
| --- | --- |
| `listEnabledOptionsByOrgId` | 启用未删行 → options（label 即展示名） |
| `resolveDefaultDocKindCode` | 优先 isDefault，否则排序首项；空则 null |
| `pageOrgEnablements` | 管理端分页（可选 orgId / keyword） |

## 5. 业务规则

| 规则 ID | 说明 |
| --- | --- |
| BR-CUS-KIND-001 | 组织×code 未删唯一 |
| BR-CUS-KIND-002 | 表单名称（label）必填 |
| BR-CUS-KIND-003 | 新建 code ∈ NursingDocKindEnum |
| BR-CUS-KIND-004 | 同组织至多一条 isDefault=true |
| BR-CUS-KIND-005 | uiKey 禁止路径 / `.vue` |
| BR-CUS-KIND-006 | 配置页更新锁定 code；App upsert 须带 id |

## 6. 变更记录

| 日期 | 说明 |
| --- | --- |
| 2026-11-29 | 单表 `cus_kind_def_org`；去 `doc_kind_def`；编码 DM-CUS-016；方法白名单与 BR 对齐代码 |
