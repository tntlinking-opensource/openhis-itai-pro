# DM-DOC-002 DocKind 单据种类配置

> **已迁移**：请改读 **[DM-CUS-016-DocKind-单据种类配置.md](./DM-CUS-016-DocKind-单据种类配置.md)** 与 **AS-BAS-CFG-002**。本文档为 v1 双表设计存档，不再维护。
>
> **限界上下文**：Document（DOC）· 单据种类与组织启用  
> **代码模块**：`zxplat-domain` `document/dockind` + `zxplat-application` `basic/dockind`（历史表 `doc_kind_def` / `doc_kind_def_org` → `cus_kind_def_org`）  
> **聚合类型**：配置型双表（定义 + 组织启用）→ **已单表化**  
> **版本**：v1.0 · **日期**：2026-11-28（**superseded 2026-11-29**）  
> **Flyway 真源**：`V102` + `V103`  
> **对应 AS**：`AS-BAS-CFG-002-单据种类配置.md`  
> **消费方（首期）**：住院护士站护理记录 init（**AS-IP-NUR-014** / IF-IP-NRC-01）；业务落库种类仍以 **DM-DIA-002** §4.6 `NursingDocKindEnum` 为准

---

## 1. 概述

### 1.1 业务定义

**单据种类配置（DocKind）** 回答：「**某组织（机构科室）在指定业务壳（如护士站护理记录 Tab）下，开放哪些子单据、叫什么、默认哪一项、前端用哪把 UI 钥匙挂组件？**」

- **`doc_kind_def`**：平台已实现的单据种类能力（编码、默认文案、`ui_key`）。  
- **`doc_kind_def_org`**：某 `adm_organization` 启用了哪些能力、展示覆盖与排序。  

本配置**不**存 Vue 路径、**不**存纸面 DOM；前端以 `ui_key` 查本地组件注册表完成挂载。业务数据行上的 `doc_kind`（如护理主表）仍写 **枚举 code**，与本配置 `code` 对齐，但不在本聚合内写临床事实。

本文档编码 **`DM-DOC-002`**；**无 FHIR 标准资源一一映射**。与 **DM-DOC-001**（库存明细快照）同属 DOC 前缀，主题不同，互不依赖。

### 1.2 核心职责

| 职责 | 说明 |
| --- | --- |
| 能力编目 | 维护平台级单据种类定义（`code` / `ui_key` / 默认标签） |
| 组织启用 | 按 `org_id` 勾选启用项、覆盖文案/`ui_key`、排序与默认项 |
| Init 下发 | 为应用层组装 `docKindOptions`（code、label、uiKey）及默认选中 |
| 与业务枚举对齐 | `code` 须能落入对应业务枚举（首期：`NursingDocKindEnum`） |
| 启停与软删 | 定义停用后组织不可新挂；组织行 `enabled=false` 不进入 options |

### 1.3 适用范围

| 场景 | 说明 |
| --- | --- |
| 护理记录子单下拉 | 博德 RECORD/ASSESSMENT/GLUCOSE；国基 RECORD/DRAINAGE 等 |
| 多组织差异配置 | 全院挂医院根，或按科室挂 `INPATIENT` 等科室节点 |
| 前端动态挂载 | init → 下拉 → `uiKey` → 组件注册表 |
| 非目标 | 低代码生成纸面；路由入库；打印二进制存本表（仅可选模板编码引用） |

### 1.4 与关键上下游及交换边界的关系

| 维度 | 上游 | 本配置 | 下游 |
| --- | --- | --- | --- |
| 职责 | 组织主数据、业务种类枚举 | 定义 + 组织启用 | 护士站护理 init / 前端注册表 |
| 引用 | `adm_organization.id`；`NursingDocKindEnum.code`（语义） | `doc_kind_def` / `doc_kind_def_org` | IF-IP-NRC-01 扩展字段；纸面组件 |
| 不负责 | 就诊可见性、体征写路径 | — | 不直接写 `dia_vital_sign` |

---

## 2. 聚合根与持久化形态

### 2.1 持久化形态

**双表配置**：

| 物理表 | 说明 |
| --- | --- |
| `doc_kind_def` | 平台单据种类定义（能力主档） |
| `doc_kind_def_org` | 组织启用行（定义 × 组织） |

> **聚合边界**：逻辑上以「单据种类配置」为一个配置主题；写侧可拆 DomainService，读侧 init 联查两表。组织行通过 `doc_kind_code`（或后续 `doc_kind_def_id`）引用定义，**禁止**无定义的孤立启用。

**高频查询**：`(tenant_id, org_id, enabled, sort_no)` 拉启用清单并回填定义默认值。

**建议索引 / 约束**：

| 名称 | 类型 | 列 | 说明 |
| --- | --- | --- | --- |
| `doc_kind_def_pkey` | PK | `id` | |
| `uk_doc_kind_def_tenant_code` | UNIQUE | `(tenant_id, code)` WHERE 未删 | 同租户种类编码唯一 |
| `uk_doc_kind_def_tenant_ui_key` | UNIQUE | `(tenant_id, ui_key)` WHERE 未删 | 同租户默认 ui_key 唯一 |
| `doc_kind_def_org_pkey` | PK | `id` | |
| `uk_doc_kind_def_org_tenant_org_code` | UNIQUE | `(tenant_id, org_id, doc_kind_code)` WHERE 未删 | 同组织同种类一行 |
| `ix_doc_kind_def_org_init` | INDEX | `(tenant_id, org_id, enabled, sort_no)` WHERE 未删 | init |

### 2.2 标识

| 属性 | 字段 | 类型 | 说明 |
| --- | --- | --- | --- |
| 定义主键 | `doc_kind_def.id` | `Long` | 雪花 |
| 种类业务码 | `doc_kind_def.code` | `String` | 与业务 `doc_kind` 对齐 |
| 启用行主键 | `doc_kind_def_org.id` | `Long` | 雪花 |
| 组织引用 | `doc_kind_def_org.org_id` | `Long` | `adm_organization.id` |

### 2.3 状态机

无独立状态机。生效由：

- 定义表 `enabled` + 未软删  
- 组织表 `enabled` + 未软删  

共同决定是否进入 init options。

```
[定义启用] + [组织启用] ──> 进入 options
任一停用/软删 ──> 不进入 options
```

---

## 3. 实体

```text
DocKindDef（定义）
════════════════════════════════
  code / default_label / ui_key / payload_mode / sort_no / enabled

DocKindDefOrg（组织启用）
════════════════════════════════
  org_id → adm_organization
  doc_kind_code → DocKindDef.code
  label? / ui_key? / sort_no / is_default / enabled / print_template_code?
```

### 3.1 单据种类定义（DocKindDef）→ `doc_kind_def`

| 属性 | 字段名 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| 定义标识 | `id` | `Long` | 是 | 主键，雪花 |
| 租户 | `tenant_id` | `Long` | 是 | 租户标识 |
| 种类编码 | `code` | `String(32)` | 是 | 与业务 doc_kind / 枚举 code 一致（首期：RECORD/ASSESSMENT/GLUCOSE/DRAINAGE） |
| 默认显示名 | `default_label` | `String(64)` | 是 | 组织未覆盖 label 时使用 |
| UI 钥匙 | `ui_key` | `String(64)` | 是 | 前端注册表 key；**不是** `.vue` 路径 |
| 载荷形态 | `payload_mode` | `String(32)` | 否 | 可选提示：NARRATIVE / ASSESSMENT_JSON / GLUCOSE_JSON / DRAINAGE_JSON |
| 排序号 | `sort_no` | `Integer` | 是 | 平台默认排序，升序；默认 100 |
| 是否启用 | `enabled` | `Boolean` | 是 | 平台能力开关；默认 true |
| 备注 | `remark` | `String(256)` | 否 | 备注 |

> 审计、软删、`version` 继承 `BaseAuditedEntity`，不展开。

### 3.2 单据种类组织启用（DocKindDefOrg）→ `doc_kind_def_org`

| 属性 | 字段名 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| 启用行标识 | `id` | `Long` | 是 | 主键，雪花 |
| 租户 | `tenant_id` | `Long` | 是 | 租户标识 |
| 组织标识 | `org_id` | `Long` | 是 | 关联 `adm_organization.id`（医院根或科室，见 §9.1） |
| 种类编码 | `doc_kind_code` | `String(32)` | 是 | 引用 `doc_kind_def.code` |
| 显示名覆盖 | `label` | `String(64)` | 否 | 空则回落定义 `default_label` |
| UI 钥匙覆盖 | `ui_key` | `String(64)` | 否 | 空则回落定义 `ui_key`；同 code 多版式时覆盖 |
| 排序号 | `sort_no` | `Integer` | 是 | 下拉排序，升序；默认 100 |
| 是否默认 | `is_default` | `Boolean` | 是 | 同租户+组织有效启用行至多一条 true |
| 是否启用 | `enabled` | `Boolean` | 是 | false 不进入 init；默认 true |
| 打印模板编码 | `print_template_code` | `String(64)` | 否 | 可选；空则纸面默认打印 |
| 备注 | `remark` | `String(256)` | 否 | 备注 |

> 审计、软删、`version` 同上。

### 3.3 子实体

> 无更深子实体；`doc_kind_def_org` 为定义的组织侧关联行，非临床子实体。

---

## 4. 值对象与术语

### 4.1 术语表

| 名词 | 定义 |
| --- | --- |
| 单据种类编码 | `code` / `doc_kind_code`，与业务落库 `doc_kind` 一致 |
| UI 钥匙 | `ui_key`，前端 `REGISTRY[uiKey]=组件` 的键；禁止存文件路径 |
| 组织启用 | 某 `org_id` 对某 `doc_kind_code` 的启用配置行 |
| 默认选中 | `is_default=true` 的启用行对应进入页默认 `docKind` |
| 回落 | 组织字段空时使用定义表对应默认值 |

### 4.2 首期种类与 UI 钥匙（与 DM-DIA-002 §4.6 对齐）

| code | default_label（示例） | ui_key（示例） |
| --- | --- | --- |
| `RECORD` | 护理记录单 | `record` |
| `ASSESSMENT` | 护理评估单 | `assessment` |
| `GLUCOSE` | 血糖监测表 | `glucose` |
| `DRAINAGE` | 引流管护理记录单 | `drainage` |

> 新增种类须先扩业务枚举与纸面组件，再写入定义表；**禁止**仅插配置行冒充未实现种类。

---

## 5. 领域事件

配置型主数据；首期可不强制领域事件。若管理端维护需要缓存失效，可采用统一变更事件（规划）：

| 事件 | 触发 | 最小载荷 | 消费方 |
| --- | --- | --- | --- |
| `DocKindDefEditedEvent`（规划） | 定义增删改/启停 | `tenantId`、`code`、`operation` | 可选缓存 |
| `DocKindDefOrgEditedEvent`（规划） | 组织启用增删改/启停 | `tenantId`、`orgId`、`docKindCode`、`operation` | 可选缓存 / init |

> 未实现前，以 DB 真源 + init 实时查询为准。

---

## 6. 领域服务（规划白名单）

### 6.1 写侧（规划）`DocKindDomainService`

| 方法（规划） | 说明 |
| --- | --- |
| `upsertDef` | 新增/更新定义；校验 code/ui_key 唯一与枚举对齐 |
| `setDefEnabled` | 启停定义 |
| `upsertOrgEnablement` | 新增/更新组织启用；定义须存在未删；**新挂或改挂 code** 时定义须启用；维护 is_default 唯一 |
| `setOrgEnablementEnabled` | 启停组织行 |
| `softDeleteDef` / `softDeleteOrgEnablement` | 软删（若产品提供） |

### 6.2 读侧（规划）`DocKindQueryService`

| 方法（规划） | 说明 |
| --- | --- |
| `listEnabledOptionsByOrgId` | 某组织启用清单：合并 label/uiKey 回落，按 sort_no |
| `resolveDefaultDocKindCode` | 默认 code；无默认则取排序首项；仍无则业务约定回落 RECORD |
| `findDefByCode` | 定义点查 |

### 6.3 应用层装配（首期挂 AS-IP-NUR-014）

`loadNurseStationNursingRecordInit` 扩展（规划字段）：

| 字段 | 说明 |
| --- | --- |
| `docKindSwitchEnabled` | 有效 options 数量 > 1 时为 true（或产品另定） |
| `defaultDocKind` | 默认 code |
| `docKindOptions[]` | `{ code, label, uiKey }` |

解析 `org_id`：取护士站当前组织上下文；若配置挂在医院根，允许「本科无配置则回落上级 HOSPITAL 节点」（**BR-DOC-KIND-006**）。

---

## 7. 不变式

| 编号 | 不变式 | 说明 |
| --- | --- | --- |
| **BR-DOC-KIND-001** | 同租户 `code` 唯一（未删） | 定义表 |
| **BR-DOC-KIND-002** | 同租户默认 `ui_key` 唯一（未删） | 定义表 |
| **BR-DOC-KIND-003** | 同租户+组织+`doc_kind_code` 唯一（未删） | 启用表 |
| **BR-DOC-KIND-004** | 启用行引用的定义须存在、未删，且（新挂时）`enabled=true` | 禁止挂已停用能力 |
| **BR-DOC-KIND-005** | 同租户+组织至多一条有效 `is_default=true` | 应用层保证 |
| **BR-DOC-KIND-006** | init 按 org 查；可配置回落上级医院根 | 粒度见 §9.1 |
| **BR-DOC-KIND-007** | `code` 须属于对应业务枚举合法值 | 首期对齐 NursingDocKindEnum |
| **BR-DOC-KIND-008** | `ui_key` 不存文件路径；仅注册钥匙 | 前后端约定 |
| **BR-DOC-KIND-009** | 写业务单据时 `doc_kind` 应落在该组织启用集合内 | 应用层 Gate（防绕过下拉） |

---

## 8. 上下文映射

### 8.1 上游

| 来源 | 关系 |
| --- | --- |
| **DM-ADM-004 Organization** | `org_id` → `adm_organization.id` |
| **DM-DIA-002 VitalSign §4.6** | 护理 `doc_kind` 枚举语义；本配置不替代枚举 |

### 8.2 下游

| 消费方 | 方式 |
| --- | --- |
| **AS-DOC-002** | 定义/组织启用维护；按 org 解析 options |
| **AS-IP-NUR-014** IF-IP-NRC-01 | init 内联下发 options（同构字段） |
| 前端护理壳 + 组件注册表 | `uiKey` 挂载纸面 |
| 写路径 list/save | 使用 `code` 作为 `docKind`；护理写路径须做 **BR-DOC-KIND-009**（见 **AS-IP-NUR-014** BR-IP-NRC-013） |

### 8.3 引用规则

| 模型 | 关系 |
| --- | --- |
| Organization | 逻辑/可选 FK 到 `adm_organization` |
| VitalSign | **无 FK**；仅 code 字符串同口径 |
| 打印模板 | `print_template_code` 逻辑引用，可空 |

---

## 9. 补充

### 9.1 组织粒度

| 口径 | `org_id` | 说明 |
| --- | --- | --- |
| 全院一套 | 医院根（`type_enum=HOSPITAL`） | 首期博德/国基推荐 |
| 按科室 | 具体科室节点 | 同院不同科不同子单时使用 |

### 9.2 与前端注册表的关系（后人必读约定）

**`ui_key` 与前端组件一对一**：库内只存注册钥匙，**禁止**存 `.vue` 路径或打包后的文件名；前端本地维护 `REGISTRY`，壳页用 init 下发的 `uiKey` 挂载。

| 层 | 内容 |
| --- | --- |
| 本表 | `ui_key` / `code` / `label`… |
| 前端代码 | `REGISTRY[ui_key] = VueSFC`（**一把钥匙对应一个组件**；新增种类须先注册再配库） |
| 壳页 | 下拉用 `code`+`label`；展示纸面用 `uiKey` → `<component :is="REGISTRY[uiKey]">`，不在壳内按种类堆 `if/else` |

| 字段 | 职责 | 落库位置 |
| --- | --- | --- |
| `code` | 业务身份；护理主表 `doc_kind`、枚举白名单 | 业务行 + 本配置 |
| `ui_key` | **仅**前端挂载钥匙；与 `REGISTRY` 一对一 | 仅本配置（组织可覆盖） |
| `label` | 下拉显示文案 | 本配置（组织可覆盖） |

> **同 code 多版式**：组织启用行覆盖 `ui_key` 即可指向另一组件；`code` 不变，历史数据仍可按 `code` 过滤。  
> **缺注册**：库有 `ui_key` 但前端 `REGISTRY` 无键 → 壳页应降级提示，禁止静默空白。

### 9.3 变更历史

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| **v1.0** | **2026-11-28** | 初版：`doc_kind_def` + `doc_kind_def_org`；org 关联 `adm_organization`；`ui_key` 注册约定；挂护理 init 规划 |
| **v1.0.1** | **2026-11-28** | §9.2 明示 `ui_key`↔组件一对一、`code`/`ui_key`/`label` 职责分工 |
| **v1.0.2** | **2026-11-28** | 配置页：定义 `code` 手输；组织启用 `doc_kind_code` 下拉取自已启用定义（非枚举 init） |

---

**本 DM 正文结束。**
