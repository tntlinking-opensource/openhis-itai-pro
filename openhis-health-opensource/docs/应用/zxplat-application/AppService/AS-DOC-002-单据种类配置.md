# 单据种类配置 · 应用服务设计（AS）

> **已迁移**：请改读 **[AS-BAS-CFG-002-单据种类配置.md](./AS-BAS-CFG-002-单据种类配置.md)**（单表 `cus_kind_def_org` / DM-CUS-016）。本文档为 v1 双表设计存档，不再维护。
>
> **文档职责（历史）**：维护平台单据种类定义与组织启用清单；为业务壳（首期：护士站护理记录）提供按组织解析的下拉 options。
>
> **编码**：AS-DOC-002 · **版本**：v1.0 · **日期**：2026-11-28（**superseded 2026-11-29**）  
> **涉及域**：DocKind（**DM-DOC-002** → **DM-CUS-016**）；Organization（**DM-ADM-004**）  
> **对应 SDD**：`AS-DOC-002-单据种类配置-SDD.md`

---

## 1. 场景概述

### 1.1 目标与边界

| 维度 | 说明 |
| --- | --- |
| **在内** | IF-DOC-KIND-01 按组织解析启用 options；IF-DOC-KIND-02/03 定义维护；IF-DOC-KIND-04/05 组织启用维护；IF-DOC-KIND-06～08 管理端分页与初始化 |
| **在外** | 护理记录 list/save/print（**AS-IP-NUR-014**）；前端组件注册表；低代码生成纸面 |
| **涉及域** | DocKind；Organization（`org_id`） |
| **编排权威** | 以本文 **§2、§4** 为准；表结构与 BR 对齐 **DM-DOC-002** |

### 1.2 角色与关键动作

| 角色 | 关键动作 |
| --- | --- |
| **运维 / 配置管理员** | 维护定义（code/uiKey/默认文案）→ 按组织勾选启用、排序、默认项 |
| **业务壳（护理 Tab）** | 进入页 → 经 **AS-IP-NUR-014** init 间接消费 options（可复用本 AS 的解析语义） |
| **系统** | `ui_key` 仅作前端注册钥匙；业务落库仍用 `code` |

### 1.3 术语与口径约定

| 术语 | 口径 |
| --- | --- |
| **种类编码 code** | 与业务 `doc_kind` / 首期 `NursingDocKindEnum` 一致 |
| **UI 钥匙 uiKey** | 前端 `REGISTRY[uiKey]`；**禁止**存 Vue 路径 |
| **组织 orgId** | `adm_organization.id`；全院一套挂医院根，或按科室挂具体节点 |
| **回落** | 组织 `label`/`uiKey` 空 → 定义表默认值 |
| **默认选中** | 同组织至多一条 `isDefault=true` |

### 1.4 本期范围与非目标

| 类别 | 内容 |
| --- | --- |
| **本期（契约）** | IF-DOC-KIND-01～08（维护 + 管理端分页/初始化） |
| **非目标** | 护理纸面 CRUD；打印二进制；路由入库 |

### 1.5 领域清单（聚合 + 职责 + DM 路径）

| 聚合 | 职责 | DM |
| --- | --- | --- |
| **DocKind** | 定义 + 组织启用 | **DM-DOC-002** |
| **Organization** | `org_id` 存在性 / 医院根回落（App 解析树） | **DM-ADM-004** |

### 1.6 业务规则（BR-*）

| 规则 ID | 描述 | 绑定 IF |
| --- | --- | --- |
| **BR-DOC-KIND-001～008** | 见 **DM-DOC-002** §7（唯一、引用、默认、uiKey 形态等） | 01～05 |
| **BR-DOC-KIND-APP-001** | 解析 options：本 `orgId` 无启用行时可回落上级医院根再查（与 DM **BR-DOC-KIND-006** 一致） | 01 |
| **BR-DOC-KIND-APP-002** | 写定义时 `code` 须属于约定业务枚举白名单（首期护理：`NursingDocKindEnum`） | 02、08 |

---

## 2. 页面与接口总览（契约概览）

| IF 编号 | 用户动作 | 接口语义 | 读/写 | 关键规则 | 涉及域 |
| --- | --- | --- | --- | --- | --- |
| IF-DOC-KIND-01 | 按组织取下拉 | 启用 options + 默认 code | 读 | BR-DOC-KIND-*、APP-001 | DocKind |
| IF-DOC-KIND-02 | 保存定义 | upsert 定义 | 写 | 001/002/007/008、APP-002 | DocKind |
| IF-DOC-KIND-03 | 启停定义 | setDefEnabled | 写 | 004 | DocKind |
| IF-DOC-KIND-04 | 保存组织启用 | upsert 启用行 | 写 | 003/004/005 | DocKind |
| IF-DOC-KIND-05 | 启停组织启用 | setOrgEnablementEnabled | 写 | — | DocKind |
| IF-DOC-KIND-06 | 定义分页 | pageDocKindDefs | 读 | — | DocKind |
| IF-DOC-KIND-07 | 组织启用分页 | pageDocKindOrgs | 读 | — | DocKind |
| IF-DOC-KIND-08 | 配置页初始化 | initDocKind（状态下拉 + 枚举白名单） | 读 | APP-002 | DocKind |

> **说明**：护士站护理 Tab **不必**直调 IF-DOC-KIND-01；可由 **IF-IP-NRC-01** 在服务端内联同一解析逻辑，避免前端双请求。管理端配置页走本 AS（含 IF-06～08）。

---

## 3. （预留）

> 契约字段明细见 **AS-SDD**；本文不写 Request/Response 列级清单（对齐 AS 文档职责分工）。

---

## 4. 接口编排说明书（业务步骤）

### IF-DOC-KIND-01 按组织解析启用 options

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 已知 `orgId`（登录科 / 配置页所选组织） |
| **主路径步骤** | 调 DocKind 读端口列启用行并回落定义默认 → 得到 options；解析 defaultDocKind；若空且允许回落 → 解析医院根再查一次 |
| **关键分支** | 仍空 → options=[]，default 由调用方回落 RECORD（护理） |
| **失败分支** | org 非法 → EX-DOC-KIND-101 |
| **查询侧说明** | 只读 |

---

### IF-DOC-KIND-02 保存单据种类定义

| 维度 | 说明 |
| --- | --- |
| **触发前提** | 配置管理员 |
| **主路径步骤** | 校验 code/uiKey → 枚举白名单 → upsertDef |
| **失败分支** | 唯一冲突 → EX-DOC-KIND-201；非法 code → EX-DOC-KIND-202 |

---

### IF-DOC-KIND-03 启停定义

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | setDefEnabled；停用后新组织不可再挂（既有启用行是否仍展示由读侧过滤定义 enabled 决定） |

---

### IF-DOC-KIND-04 保存组织启用

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | 校验定义存在且未删；**新挂或改挂其他 code** 时定义须 `enabled=true`（BR-DOC-KIND-004）→ upsertOrgEnablement；处理 isDefault 唯一 |
| **失败分支** | 定义不可用 → EX-DOC-KIND-203；默认冲突由领域清旗保证 |
| **配置页 UX** | 「种类编码」下拉数据源 = **已维护且启用的平台定义**（`pageDocKindDefs` / 当前页 `defRows`），**不是** IF-08 枚举列表；无启用定义时禁止打开新增并提示先维护定义 |

---

### IF-DOC-KIND-05 启停组织启用

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | setOrgEnablementEnabled；停用行不进入 options |

---

### IF-DOC-KIND-06 定义分页

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | 分页窗口 Gate → `pageDefs`（关键字匹配 code/defaultLabel/uiKey）→ DTO |

### IF-DOC-KIND-07 组织启用分页

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | 分页窗口 Gate → `pageOrgEnablements`（可选 orgId + 关键字）→ DTO |

### IF-DOC-KIND-08 配置页初始化

| 维度 | 说明 |
| --- | --- |
| **主路径步骤** | 返回状态下拉 + `NursingDocKindEnum` 白名单选项 |
| **口径** | 定义表「种类编码」为**手输**（后端仍按枚举白名单校验 APP-002）；枚举选项仅作参考/提示，**不**作为组织启用下拉数据源。前端消费须解包 `ApiResponse.data`（与 frequency 等配置页一致） |

---

## 5. 业务异常与用户提示

| 语义代码 | 场景 | 用户提示方向 | 可重试 |
| --- | --- | --- | --- |
| EX-DOC-KIND-101 | 组织无效 | 请选择有效科室/机构 | 是 |
| EX-DOC-KIND-201 | code/uiKey 冲突 | 编码或 UI 钥匙已存在 | 否 |
| EX-DOC-KIND-202 | code 不在白名单 | 不支持的单据种类 | 否 |
| EX-DOC-KIND-203 | 定义不可用 | 请先启用该单据种类定义 | 是 |
| EX-DOC-KIND-301 | 行不存在 | 请刷新后重试 | 否 |

---

## 6. 事件语义与消费方

| 事件语义 | 触发相位 | 典型消费方 |
| --- | --- | --- |
| DocKind 定义/启用变更（规划） | IF-02～05 | 可选缓存；护理 init 实时查库可不订阅 |

---

## 7. 非功能性需求

| 类别 | 要求 |
| --- | --- |
| **性能** | 按 org 拉 options ≤200ms（本地库） |
| **事务** | 写路径领域/框架 UoW；App 禁止显式 `@Transactional` |
| **一致性** | 与 **DM-DOC-002** / **DM-DOC-002-SDD** 对齐 |

---

## 8. 测试要点（业务视角）

| 类别 | 要点 |
| --- | --- |
| **正向** | 组织启用三项 → options 顺序/文案/uiKey 正确；默认项唯一 |
| **回落** | 组织 label 空 → 用 defaultLabel；本科无配置 → 医院根 |
| **校验** | 重复 code；挂已停用定义失败 |
| **消费** | 护理 IF-IP-NRC-01 扩展字段与本解析语义一致 |

---

## 9. 关联文档与变更历史

| 类型 | 路径 |
| --- | --- |
| DM | `DM-DOC-002-DocKind-单据种类配置.md` |
| Domain SDD | `DM-DOC-002-DocKind-单据种类配置-SDD.md` |
| App SDD | `AS-DOC-002-单据种类配置-SDD.md` |
| 消费方 | `AS-IP-NUR-014`（IF-IP-NRC-01 内联 options） |

| 版本 | 日期 | 说明 |
| --- | --- | --- |
| v1.0 | 2026-11-28 | 初版：定义/组织启用维护 + 按 org 解析 options；护理 init 为消费方 |
