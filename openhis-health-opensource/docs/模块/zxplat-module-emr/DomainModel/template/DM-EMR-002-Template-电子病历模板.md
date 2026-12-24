# DM-EMR-002 Template 电子病历模板

> **限界上下文**：电子病历（EMR 插件）  
> **代码模块**：`zxplat-plugin/zxplat-module-emr/module-emr-domain`  
> **包**：`com.zxplat.plugin.emr.domain.template`  
> **聚合类型**：单表实体聚合  
> **版本**：v1.2 · **日期**：2026-10-26 · **模式**：B（代码先行回写）  
> **写侧**：`TemplateDomainService`（Command）；应用层解析会话后落 Command

---

## 1. 概述

### 1.1 业务定义

**电子病历模板（Template）** 是可复用的病历正文骨架（现行 **Canvas 信封 JSON**；见 [18-Canvas病历与content契约.md](../../18-Canvas病历与content契约.md)），按 **范围**（个人/科室/全院）与 **就诊类别/站别** 控制医生站可见性。个人/科室范围支持 **同表一层文件夹**（`is_folder=true` 行作分组容器，模板经 `parent_id` 挂载）。

### 1.2 核心职责

| 职责 | 说明 |
| --- | --- |
| 模板 CRUD | 创建、更新、软删、启用/停用、复制 |
| 同表文件夹 | 个人/科室一层分组；文件夹无正文；删文件夹清空子模板 `parent_id` |
| 范围 | PERSONAL（owner）/ DEPARTMENT（organizationId）/ HOSPITAL |
| 站别可见 | `TemplateStationKind` + `encounterClassCode` 过滤 |
| 关联文书类型 | `documentTypeCode` |

### 1.3 不做的事

- 不创建文书实例（见 DM-EMR-001）  
- 不解析元数据芯片（见 DM-EMR-003）  
- 不实现 PDF

---

## 2. 聚合根与持久化形态

| 物理表 | 实体 | 说明 |
| --- | --- | --- |
| `emr_template` | `Template` | 聚合根单表 |

**唯一**：`code` 列 unique。

---

## 3. 实体

### 3.1 Template

| 字段名（Java） | 列 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| `id` | `id` | Long | 系统 | 主键 |
| `name` | `name` | String(128) | 否 | 名称 |
| `code` | `code` | String(64) | 是 | 唯一编码；创建/复制时命令可空，空则领域分配 `TPL`+UUID |
| `documentTypeCode` | `document_type_code` | String(32) | 否 | 文书类型 |
| `scopeLevel` | `scope_level` | String(16) | 是 | PERSONAL/DEPARTMENT/HOSPITAL |
| `ownerPractitionerId` | `owner_practitioner_id` | Long | 条件 | PERSONAL 必填 |
| `organizationId` | `organization_id` | Long | 条件 | DEPARTMENT 必填 |
| `parentId` | `parent_id` | Long | 否 | 父文件夹 id（同表自引用）；仅非文件夹且个人/科室可挂；文件夹自身为空 |
| `folder` | `is_folder` | Boolean | 是 | `true`=同表文件夹节点（无正文、无 `documentTypeCode`）；默认 `false` |
| `encounterClassCode` | `encounter_class_code` | String(16) | 否 | AMB/IMP/OBSENC |
| `encounterClassEnum` | `encounter_class_enum` | Integer | 否 | 遗留 |
| `encounterTypeEnum` | `encounter_type_enum` | Integer | 否 | 子类型；空=全部 |
| `content` | `content` | TEXT | 否 | 模板 JSON |
| `enabled` | `is_enabled` | Boolean | 是 | 启用 |
| 审计/租户/软删 | 基类 | — | — | |

---

## 4. 值对象（含枚举）

| 名称 | 存库 | 说明 |
| --- | --- | --- |
| `TemplateScopeLevel` | String code | PERSONAL / DEPARTMENT / HOSPITAL |
| `TemplateStationKind` | 应用层过滤用枚举 | 门诊/住院等站别 |
| 就诊类别 | String `encounter_class_code` | 与 EncounterClass.code 对齐 |

---

## 5. 领域事件

本期无领域事件。

---

## 6. 领域服务

### 6.1 写侧

| 方法 | 命令 | 说明 |
| --- | --- | --- |
| `createTemplate` | `CreateTemplateCommand` | 编码空则分配否则唯一；范围组合；可建文件夹（`folder=true`）或挂 `parentId` |
| `updateTemplate` | `UpdateTemplateCommand` | 增量更新；范围变更重验；可改 `parentId`（`parentIdSpecified`） |
| `deleteTemplate` | `DeleteTemplateCommand` | 软删；文件夹先清空子模板 `parent_id` |
| `setTemplateEnabled` | `SetTemplateEnabledCommand` | 启用切换 |
| `copyTemplate` | `CopyTemplateCommand` | 继承源模板范围与内容及 `parentId`；新 code 空则分配；**文件夹不可复制** |

实现类：`com.zxplat.plugin.emr.domain.template.service.TemplateDomainService`。  
医生站「另存为」的会话 practitioner/org 解析在 `TemplateAppService`，再写入 Command。

### 6.2 读侧

| 逻辑操作 | 实现落点 |
| --- | --- |
| 分页/列表 | `TemplateRepository` + Specification |
| 站别可见列表 | `TemplateAppService.listForStation` |
| 按 ID 取正文 | `getContent` / `getTemplate` |
| 经 DocumentManager | `DocumentManager.getTemplateById` |

---

## 7. 不变式

| 规则 ID | 描述 |
| --- | --- |
| BR-EMR-TPL-001 | `code` 租户内唯一；创建/复制时命令可空则领域生成 `TPL`+UUID |
| BR-EMR-TPL-002 | PERSONAL 须 `ownerPractitionerId`；DEPARTMENT 须 `organizationId` |
| BR-EMR-TPL-003 | 医生站仅见 `enabled=true` 且范围/站别匹配的模板 |
| BR-EMR-TPL-004 | 软删不可见 |
| BR-EMR-TPL-005 | **全院（HOSPITAL）禁止文件夹与 `parent_id` 挂载** |
| BR-EMR-TPL-006 | **文件夹仅一层**：文件夹自身 `parent_id` 必须空；模板不可再挂文件夹的父节点 |
| BR-EMR-TPL-007 | 父节点须存在、`is_folder=true`、未软删，且与模板 **scope 一致**（个人同 owner / 科室同 organization） |
| BR-EMR-TPL-008 | 文件夹无正文/`documentTypeCode`；**不可复制**；软删时先清空子模板 `parent_id` |

---

## 8. 上下文映射

| 方向 | 协作方 | 关系 |
| --- | --- | --- |
| 下游 | Document.create | 读 content 初始化文书 |
| 下游 | 医生站病历 / 模板管理 AS | 列表与维护 |
| 并列 | DocumentType | `documentTypeCode` 关联 |

---

## 9. 补充

| 日期 | 版本 | 说明 |
| --- | --- | --- |
| 2026-12-02 | v1.3 | **代码先行回写**：创建/复制时 `code` 可空，领域分配 `TPL`+UUID（不再用 `_copy` 后缀） |
| 2026-10-26 | v1.2 | **代码先行回写**：同表一层文件夹（`parent_id`/`is_folder`）；**BR-EMR-TPL-005～008**；Flyway `V7__emr_template_folder_name.sql`（弃用曾用 `folder_name` 列） |
| 2026-09-24 | v1.0 | Mode B 回写 |
| 2026-09-24 | v1.1 | 落地 `TemplateDomainService` + Command；关闭 AS Gap-EMR-TPL-001 |
