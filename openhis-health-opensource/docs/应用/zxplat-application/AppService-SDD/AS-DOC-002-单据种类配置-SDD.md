# 单据种类配置 · 应用服务详细设计（SDD）

> **已迁移**：请改读 **AS-BAS-CFG-002** / **DM-CUS-016**。本文为 v1 双表 SDD 存档，不再维护。
>
> 编码：AS-DOC-002-SDD  
> 版本：v1.0 | 日期：2026-11-28（**superseded 2026-11-29**）  
> 编排权威：`AS-BAS-CFG-002-单据种类配置.md`  
> 方法权威：`DM-CUS-016`  
> 实现状态：单表化已落地（`cus_kind_def_org` / V103）

---

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| 模块 | DOC · 单据种类配置 |
| 实现阶段口径 | IF-DOC-KIND-01～08；包 `document/dockind` + `basic/dockind`；AppService **`DocKindAppService`**；HTTP 前缀 **`docKind`** |
| 编排权威 | AS-DOC-002 v1.0 |
| 严格对齐 | IF **IF-DOC-KIND-01～08** |
| Out of scope | 护理写路径；前端注册表实现 |

**消费方内联**：`NurseStationNursingRecordAppService#loadNurseStationNursingRecordInit` 可直接调 `DocKindQueryService`（或本 AS 私有 Support），**不必** HTTP 再调 IF-01。

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| HTTP | 一律 **POST** |
| 事务 | App **禁止** `@Transactional` |
| `orgId` | `Long` → `adm_organization.id` |
| options 元素 | `code` / `label` / `uiKey`（及可选 `printTemplateCode`） |

---

## 2. 依赖

| 依赖 | 用途 |
| --- | --- |
| `DocKindDomainService` / `DocKindQueryService` | 写读端口（**DM-DOC-002-SDD**） |
| Organization 读端口 | 校验 org；解析医院根（回落） |
| `NursingDocKindEnum`（首期） | BR-DOC-KIND-APP-002 白名单 |

---

## 3. 按接口 ID 命名展开

### 3.1 应用服务接口（规划）

| IF | 方法 | HTTP |
| --- | --- | --- |
| IF-DOC-KIND-01 | `listDocKindOptionsByOrg` | `POST /api/app/docKind/listDocKindOptionsByOrg` |
| IF-DOC-KIND-02 | `upsertDocKindDef` | `POST /api/app/docKind/upsertDocKindDef` |
| IF-DOC-KIND-03 | `setDocKindDefEnabled` | `POST /api/app/docKind/setDocKindDefEnabled` |
| IF-DOC-KIND-04 | `upsertDocKindDefOrg` | `POST /api/app/docKind/upsertDocKindDefOrg` |
| IF-DOC-KIND-05 | `setDocKindDefOrgEnabled` | `POST /api/app/docKind/setDocKindDefOrgEnabled` |
| IF-DOC-KIND-06 | `pageDocKindDefs` | `POST /api/app/docKind/pageDocKindDefs` |
| IF-DOC-KIND-07 | `pageDocKindDefOrgs` | `POST /api/app/docKind/pageDocKindDefOrgs` |
| IF-DOC-KIND-08 | `initDocKind` | `POST /api/app/docKind/initDocKind` |

### 3.1.1 IF-DOC-KIND-01 `listDocKindOptionsByOrg`

**Request**

| 字段 | 类型 | 必填 |
| --- | --- | --- |
| `orgId` | Long | 是 |

**Response**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `docKindSwitchEnabled` | Boolean | options.size > 1 |
| `defaultDocKind` | String | 可空；调用方回落 |
| `docKindOptions` | List | `{ code, label, uiKey, printTemplateCode? }` |

**编排序列**

| 序号 | 阶段 | 调用 |
| --- | --- | --- |
| 1 | Gate | orgId 非空；组织存在 |
| 2 | Qry | `DocKindQueryService#listEnabledOptionsByOrgId` |
| 3 | Pre | 若空 → 解析 HOSPITAL 根 → 再 Qry（**BR-DOC-KIND-APP-001**） |
| 4 | Asm | `defaultDocKind` = `resolveDefaultDocKindCode`；组装 Response |

### 3.1.2 IF-DOC-KIND-02 `upsertDocKindDef`

**Request**：对齐 `UpsertDocKindDefCommand` 字段（无系统租户外填）。

**编排序列**：Pre 枚举白名单 → `DocKindDomainService#upsertDef` → 返回 id。

### 3.1.3 IF-DOC-KIND-03 `setDocKindDefEnabled`

**编排序列**：`setDefEnabled`。

### 3.1.4 IF-DOC-KIND-04 `upsertDocKindDefOrg`

**编排序列**：Gate org → `upsertOrgEnablement`。

### 3.1.5 IF-DOC-KIND-05 `setDocKindDefOrgEnabled`

**编排序列**：`setOrgEnablementEnabled`。

### 3.1.6 IF-DOC-KIND-06 `pageDocKindDefs`

**编排序列**：分页 Gate → `DocKindQueryService#pageDefs` → DTO。

### 3.1.7 IF-DOC-KIND-07 `pageDocKindDefOrgs`

**编排序列**：分页 Gate → `DocKindQueryService#pageOrgEnablements` → DTO。

### 3.1.8 IF-DOC-KIND-08 `initDocKind`

**编排序列**：装配状态下拉 + `NursingDocKindEnum` 选项。

---

## 4. 与护理 init 的衔接

| 项 | 约定 |
| --- | --- |
| 扩展 Response | `LoadNurseStationNursingRecordInitResponse` 增加与 IF-01 同构的 `docKindSwitchEnabled` / `defaultDocKind` / `docKindOptions` |
| 解析 org | 护士站当前登录/管辖组织；回落医院根（`resolveHospitalRootOrgId`） |
| 写校验 | 护理 save **须** Gate：`docKind` ∈ 启用集合（**BR-DOC-KIND-009** / **BR-IP-NRC-013** → **EX-IP-NRC-206**） |

---

## 5. 异常映射

| 语义代码 | 触发 |
| --- | --- |
| EX-DOC-KIND-101 | org 无效 |
| EX-DOC-KIND-201 | 唯一冲突 |
| EX-DOC-KIND-202 | code 白名单失败 |
| EX-DOC-KIND-203 | 定义不可用 |
| EX-DOC-KIND-301 | 行不存在 |

---

## 6. 测试要点

| 用例 | 预期 |
| --- | --- |
| 组织三项启用 | options 3；switch=true |
| label 空 | 用 defaultLabel |
| 本科空+医院根有 | 回落后有 options |
| 挂停用定义 | EX-DOC-KIND-203 |
| 护理 init | Response 含同构字段 |

---

## 7. 变更历史

| 版本 | 日期 | 说明 |
| --- | --- | --- |
| v1.0 | 2026-11-28 | 初版；对齐 AS-DOC-002 / DM-DOC-002 |
