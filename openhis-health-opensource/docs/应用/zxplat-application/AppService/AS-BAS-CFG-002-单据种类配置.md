# AS-BAS-CFG-002 单据种类配置

> **编码**：AS-BAS-CFG-002 · **菜单**：基础数据 · **菜单名**：单据种类 · **路径**：`/basic/dockind`  
> **AppService**：`DocKindAppService` → `/api/app/docKind/*`  
> **版本**：v2.0 · **日期**：2026-11-29  
> **领域**：DM-CUS-016（单表 `cus_kind_def_org`）；组织 DM-ADM-004  
> **替代**：原 AS-DOC-002（平台定义 + 组织启用双表）

## 1. 场景与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | 组织配置行编辑/启停；按医院根解析护理 init options；配置页分页列表 |
| **在外** | 护理纸面 CRUD（AS-IP-NUR-014）；配置页不新增行（由表单生成写入） |
| **表** | `cus_kind_def_org`（原 `doc_kind_def_org`；平台表 `doc_kind_def` 已废弃） |

## 2. 接口

| IF | 方法 | 说明 |
| --- | --- | --- |
| IF-DOC-KIND-01 | `listDocKindOptionsByOrg` | 按 org 上溯医院根，取启用 options |
| IF-DOC-KIND-04 | `upsertDocKindOrg` | **编辑**配置行（须带 id；种类编码只读；表单名称必填） |
| IF-DOC-KIND-05 | `setDocKindOrgEnabled` | 启停 |
| IF-DOC-KIND-07 | `pageDocKindOrgs` | 分页（科室 / 表单名称 / 状态） |

> 护士站护理 Tab 经 **IF-IP-NRC-01** 内联同一读语义，不必直调 IF-01。  
> 配置页无新增、种类编码只读，**不再需要** init 下拉（已删 IF-DOC-KIND-08）。

## 3. 业务规则

| 规则 | 说明 |
| --- | --- |
| 医院根 | 登录部门/会话医院上溯 `adm_organization` 医院根后查启用行（与护理 IF-IP-NRC-01 同口径） |
| BR-CUS-KIND-002 | 表单名称 `label` 必填；下拉展示用 |
| BR-CUS-KIND-003 / 006 | 配置页只读 code；新建须 ∈ `NursingDocKindEnum`；App upsert 须带 id |
| BR-CUS-KIND-001 | 同组织同码未删唯一 |
| BR-CUS-KIND-004 | 同组织至多一条 `isDefault=true` |
| BR-CUS-KIND-005 | uiKey 禁止路径 / `.vue` |

已移除（相对 AS-DOC-002）：IF-DOC-KIND-02/03/06（平台定义维护/启停/分页）、IF-DOC-KIND-08（配置页 init）。

## 4. 前端

- 单列表：科室、表单名称、状态；操作：编辑 / 启停  
- 编辑弹窗：科室、种类编码（只读）、表单名称（必填）、UI 钥匙、排序、默认、启用等  
- 无「平台定义」Tab、无「新增」

## 5. 环境与种子

- 平台：`V102` 初建双表 → `V103` 回填、`rename` → `cus_kind_def_org`、drop `doc_kind_def`  
- 博德：`project-H15050200021` V7（RECORD/ASSESSMENT/GLUCOSE）  
- 国基：`project-H22010202493` V2（RECORD/DRAINAGE）

## 6. 变更记录

| 日期 | 说明 |
| --- | --- |
| 2026-11-29 | 单表化：去平台定义；配置页仅编辑/启停；编码 AS-BAS-CFG-002；删 init/payloadMode 死代码 |
| 2026-11-29 | 命名去 Def：`DocKindOrg*`；HTTP `pageDocKindOrgs` / `upsertDocKindOrg` / `setDocKindOrgEnabled` |
