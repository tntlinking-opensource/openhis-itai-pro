# DM-DOC-002 DocKind 单据种类配置 · DomainModel-SDD

> **已迁移**：请改读 **[DM-CUS-016-DocKind-单据种类配置.md](../DomainModel/DM-CUS-016-DocKind-单据种类配置.md)**。本文为 v1 双表 SDD 存档，不再维护。
>
> **对应 DM**：`DM-CUS-016`（替代本文件与 DM-DOC-002）  
> **目标工程**：`zxplat-core/zxplat-domain`  
> **限界上下文**：本地扩展 · 单据种类  
> **聚合**：DocKind（单表 `cus_kind_def_org`；原双表已废弃）  
> **实现状态**：单表化已落地（`V103__cus_kind_def_org.sql`）

---

## 输入完整性检查结果

| 最小输入项 | 状态 | 说明 |
| ---------- | ---- | ---- |
| DM 路径 | 满足 | 已绑定 DM-DOC-002 v1.0 |
| SDD 输出路径 | 满足 | 本文件 |
| 目标模块 | 满足 | `zxplat-domain`（`document` 包） |
| 包规则 `com.zxplat.domain.document.dockind` | 满足 | 全小写子包 `dockind` |
| 固定技术口径（ID Long、时间 LocalDateTime、软删、beforeCommit、分页等） | 满足 | 见 §3、§9 |
| DM 第 6 章写/读白名单 | 满足 | §5：写 5 方法（规划）、读 3 方法（规划） |
| DM 第 7 章 BR | 满足 | §6 映射 BR-DOC-KIND-001～009 |
| DM 第 5 章事件 | 满足 | §7（规划 2 事件；首期可不发） |

**与 DM 显式差异**

| 点 | DM 差异位置 | SDD 采纳 |
| -- | ----------- | -------- |
| 组织引用 | DM §3.2 `org_id` | 实体字段 `orgId`；**无**强制 JPA `@ManyToOne`，逻辑引用 `adm_organization.id` |
| 定义引用 | DM 可用 code 或后续 def_id | **首期**启用行存 `docKindCode`（String），与定义 `code` 对齐；不强制 FK 列 `doc_kind_def_id` |
| 事件 | DM §5 规划 | 首期实现可省略 publish；管理端缓存需要时再开 |
| App 消费 | DM §6.3 | 维护口 **AS-DOC-002**；护理 init 扩展挂 **AS-IP-NUR-014**；本 SDD 只定域端口 |

---

## 1. 设计目标与边界

### 1.1 设计目标

- 固化 **`doc_kind_def`** / **`doc_kind_def_org`** 实体、仓储、DomainService 与 QueryService，使下一会话可 **一次性** 生成 DOC 域实现并通过编译。
- 读路径 **`listEnabledOptionsByOrgId`** 供护理 init 组装 `docKindOptions`（code / label / uiKey）。
- `ui_key` 仅作前端注册钥匙；**禁止**持久化 Vue 路径。

### 1.2 边界

- **在内**：定义主档、组织启用行、启停/软删、唯一约束、默认项唯一、按 org 列启用 options。
- **在外**：护士站就诊可见性、VitalSign 写路径、前端组件注册表、Flyway 种子数据内容（博德/国基具体行由迁移或运维维护）。
- **跨域仅端口声明**：`orgId` → Organization；`code` 语义对齐 **DM-DIA-002** §4.6 `NursingDocKindEnum`（首期）；不落库外域实体。

---

## 2. 工程落点与包结构

### 2.1 Maven 模块

- 模块：`zxplat-domain`。

### 2.2 包结构（`com.zxplat.domain.document.dockind`）

| 相对包 | 内容 |
| ------ | ---- |
| `entity` | `DocKindDefEntity`、`DocKindDefOrgEntity` |
| `command` | 一方法一命令（见 §5.1） |
| `repository` | `DocKindDefRepository`、`DocKindDefOrgRepository` |
| `service` | `DocKindDomainService`、`DocKindQueryService` |
| `queries` | （若需分页管理端再补 `DocKind*PageQuery`） |
| `queries.model` | `DocKindOptionQueryModel`、`DocKindDefQueryModel` |
| `share.events` | `com.zxplat.domain.share.events.document.dockind`（规划） |

---

## 3. 类型 / 字段命名 / 注解规则

| 规则 | 说明 |
| ---- | ---- |
| 主键 / 外键 | `Long`；聚合行主键 `id`；`orgId` 为逻辑外键 |
| 时间 | 审计字段 `LocalDateTime` |
| `enabled` / `isDefault` / `isDeleted` | `Boolean` |
| `code` / `docKindCode` / `uiKey` / `label` | `String` |
| `sortNo` / `version` | `Integer` |
| 软删 | `Boolean isDeleted`，框架默认过滤 |
| 实体 | `@Entity` + `@Table` + `@Column` |
| 仓储 | `interface … extends JpaRepository<…, Long>`；复杂唯一校验用派生方法名 |
| 事务 | DomainService / QueryService **不** 声明 `@Transactional`；随 AppService UoW |
| 事件 | 规划：`new XxxEvent` + `publishBeforeCommit`；首期可空实现 |

---

## 4. 实体 / 值对象 / 枚举 / 仓储 / 查询契约

### 4.1 表与实体映射

| 逻辑表 | 实体类 | 说明 |
| ------ | ------ | ---- |
| `doc_kind_def` | `DocKindDefEntity` | DM §3.1 平台定义 |
| `doc_kind_def_org` | `DocKindDefOrgEntity` | DM §3.2 组织启用 |

### 4.2 `DocKindDefEntity`（字段级契约）

| 字段名（Java） | 列名 | 类型 | 必填 | 说明 / 约束 |
| -------------- | ---- | ---- | ---- | ----------- |
| `id` | `id` | `Long` | 系统 | 主键 Snowflake |
| `tenantId` | `tenant_id` | `Long` | 是 | 租户 |
| `code` | `code` | `String` | 是 | **BR-DOC-KIND-001**；对齐业务枚举 |
| `defaultLabel` | `default_label` | `String` | 是 | 默认下拉文案 |
| `uiKey` | `ui_key` | `String` | 是 | **BR-DOC-KIND-002** / **008** |
| `payloadMode` | `payload_mode` | `String` | 否 | 可选载荷形态提示 |
| `sortNo` | `sort_no` | `Integer` | 是 | 默认 100 |
| `enabled` | `enabled` | `Boolean` | 是 | 默认 true |
| `remark` | `remark` | `String` | 否 | 备注 |

**不变式方法（实现命名）**：`assertRequiredFields`、`assertCodeAndUiKeyShape`。

### 4.3 `DocKindDefOrgEntity`（字段级契约）

| 字段名（Java） | 列名 | 类型 | 必填 | 说明 / 约束 |
| -------------- | ---- | ---- | ---- | ----------- |
| `id` | `id` | `Long` | 系统 | 主键 Snowflake |
| `tenantId` | `tenant_id` | `Long` | 是 | 租户 |
| `orgId` | `org_id` | `Long` | 是 | `adm_organization.id` |
| `docKindCode` | `doc_kind_code` | `String` | 是 | 引用定义 `code`；**BR-DOC-KIND-003/004** |
| `label` | `label` | `String` | 否 | 空则读侧回落 `defaultLabel` |
| `uiKey` | `ui_key` | `String` | 否 | 空则读侧回落定义 `uiKey` |
| `sortNo` | `sort_no` | `Integer` | 是 | 默认 100 |
| `isDefault` | `is_default` | `Boolean` | 是 | **BR-DOC-KIND-005** |
| `enabled` | `enabled` | `Boolean` | 是 | 默认 true |
| `printTemplateCode` | `print_template_code` | `String` | 否 | 可选打印模板 |
| `remark` | `remark` | `String` | 否 | 备注 |

**不变式方法（实现命名）**：`assertRequiredFields`、`clearDefaultFlag`（同组织切换默认时用）。

### 4.4 子实体

无更深子实体。双表为同一配置主题下的定义与启用行。

### 4.5 仓储接口

#### 4.5.1 `DocKindDefRepository`

- `extends JpaRepository<DocKindDefEntity, Long>`
- `findByTenantIdAndCodeAndIsDeletedFalse(Long tenantId, String code)`
- `existsByTenantIdAndCodeAndIsDeletedFalse(...)`
- `existsByTenantIdAndUiKeyAndIsDeletedFalse(...)`
- `existsByTenantIdAndCodeAndIsDeletedFalseAndIdNot(...)`（更新唯一）
- `existsByTenantIdAndUiKeyAndIsDeletedFalseAndIdNot(...)`

#### 4.5.2 `DocKindDefOrgRepository`

- `extends JpaRepository<DocKindDefOrgEntity, Long>`
- `findByTenantIdAndOrgIdAndDocKindCodeAndIsDeletedFalse(...)`
- `existsByTenantIdAndOrgIdAndDocKindCodeAndIsDeletedFalse(...)`
- `existsByTenantIdAndOrgIdAndDocKindCodeAndIsDeletedFalseAndIdNot(...)`
- `findAllByTenantIdAndOrgIdAndEnabledTrueAndIsDeletedFalseOrderBySortNoAscIdAsc(...)`
- `findByTenantIdAndOrgIdAndIsDefaultTrueAndIsDeletedFalse(...)`（默认项）
- `findAllByTenantIdAndOrgIdAndIsDefaultTrueAndIsDeletedFalse(...)`（切换默认前批量清旗）

### 4.6 查询模型（`queries.model`）

#### 4.6.1 `DocKindOptionQueryModel`（`listEnabledOptionsByOrgId`）

| 字段名（Java） | 类型 | 来源 | 说明 |
| -------------- | ---- | ---- | ---- |
| `code` | `String` | org.`doc_kind_code` | 业务 docKind |
| `label` | `String` | org.`label` 非空 ? 之 : def.`default_label` | 下拉文案 |
| `uiKey` | `String` | org.`ui_key` 非空 ? 之 : def.`ui_key` | 前端注册钥匙 |
| `sortNo` | `Integer` | org.`sort_no` | 排序 |
| `isDefault` | `Boolean` | org.`is_default` | 是否默认 |
| `printTemplateCode` | `String` | org.`print_template_code` | 可空 |
| `payloadMode` | `String` | def.`payload_mode` | 可空 |

#### 4.6.2 `DocKindDefQueryModel`（`findDefByCode`）

| 字段名（Java） | 类型 | 来源（表.列） | 说明 |
| -------------- | ---- | ------------- | ---- |
| `id` | `Long` | `id` | 定义主键 |
| `code` | `String` | `code` | 种类编码 |
| `defaultLabel` | `String` | `default_label` | 默认文案 |
| `uiKey` | `String` | `ui_key` | 默认钥匙 |
| `payloadMode` | `String` | `payload_mode` | 可空 |
| `sortNo` | `Integer` | `sort_no` | 平台排序 |
| `enabled` | `Boolean` | `enabled` | 平台开关 |

---

## 5. 写读方法契约

### 5.1 写侧 — `DocKindDomainService`

#### 5.1.1 `upsertDef(UpsertDocKindDefCommand cmd)` → `Long`

**命令文件**：`UpsertDocKindDefCommand.java`

| 字段 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |
| `id` | `Long` | 否 | 有则更新，无则新建 |
| `code` | `String` | 是 | **BR-DOC-KIND-001/007** |
| `defaultLabel` | `String` | 是 | |
| `uiKey` | `String` | 是 | **BR-DOC-KIND-002/008** |
| `payloadMode` | `String` | 否 | |
| `sortNo` | `Integer` | 否 | 缺省 100 |
| `enabled` | `Boolean` | 否 | 缺省 true |
| `remark` | `String` | 否 | |
| `operatorId` | `Long` | 否 | 事件用 |

**返回值**：`Long` — 持久化后的定义 `id`。

| 绑定项 | 内容 |
| ------ | ---- |
| `entityInvariantMethod` | `assertRequiredFields` |
| `repositoryChecks` | code / uiKey 唯一（更新排除自身） |
| `eventPublishAnchor` | 规划 `DocKindDefEditedEvent` |
| `unitTestCaseId` | `TC-DM-DOC-002-W-001` |

---

#### 5.1.2 `setDefEnabled(SetDocKindDefEnabledCommand cmd)` → `void`

| 字段 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |
| `id` | `Long` | 是 | 定义主键 |
| `enabled` | `Boolean` | 是 | 目标开关 |
| `operatorId` | `Long` | 否 | |

`unitTestCaseId`：`TC-DM-DOC-002-W-002`

---

#### 5.1.3 `upsertOrgEnablement(UpsertDocKindDefOrgCommand cmd)` → `Long`

**命令文件**：`UpsertDocKindDefOrgCommand.java`

| 字段 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |
| `id` | `Long` | 否 | 有则更新 |
| `orgId` | `Long` | 是 | |
| `docKindCode` | `String` | 是 | 须对应已启用定义（**BR-DOC-KIND-004**） |
| `label` | `String` | 否 | |
| `uiKey` | `String` | 否 | |
| `sortNo` | `Integer` | 否 | 缺省 100 |
| `isDefault` | `Boolean` | 否 | 缺省 false；true 时先清同组织其它默认（**BR-DOC-KIND-005**） |
| `enabled` | `Boolean` | 否 | 缺省 true |
| `printTemplateCode` | `String` | 否 | |
| `remark` | `String` | 否 | |
| `operatorId` | `Long` | 否 | |

**返回值**：`Long` — 启用行 `id`。

`unitTestCaseId`：`TC-DM-DOC-002-W-003`

---

#### 5.1.4 `setOrgEnablementEnabled(SetDocKindDefOrgEnabledCommand cmd)` → `void`

| 字段 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |
| `id` | `Long` | 是 | 启用行主键 |
| `enabled` | `Boolean` | 是 | |
| `operatorId` | `Long` | 否 | |

`unitTestCaseId`：`TC-DM-DOC-002-W-004`

---

#### 5.1.5 `softDeleteOrgEnablement(SoftDeleteDocKindDefOrgCommand cmd)` → `void`（可选产品提供）

| 字段 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |
| `id` | `Long` | 是 | |
| `operatorId` | `Long` | 否 | |

> 定义软删 `softDeleteDef` 同形；若产品仅停用不删，可只实现 §5.1.2 / §5.1.4。

`unitTestCaseId`：`TC-DM-DOC-002-W-005`

---

### 5.2 读侧 — `DocKindQueryService`

所有查询默认 `isDeleted=false`。

| 方法 | 入参 | 出参 | 关键实现 | `unitTestCaseId` |
| ---- | ---- | ---- | -------- | ---------------- |
| `listEnabledOptionsByOrgId` | `tenantId`, `orgId` | `List<DocKindOptionQueryModel>` | 启用 org 行 + join/批量装定义；过滤定义 `enabled=true`；`sortNo ASC, id ASC` | `TC-DM-DOC-002-R-001` |
| `resolveDefaultDocKindCode` | `tenantId`, `orgId` | `String` | options 中 `isDefault=true` 优先；否则首项；仍空则调用方回落 `RECORD` | `TC-DM-DOC-002-R-002` |
| `findDefByCode` | `tenantId`, `code` | `DocKindDefQueryModel`（可空） | `findByTenantIdAndCodeAndIsDeletedFalse` | `TC-DM-DOC-002-R-003` |

**读方法注释锚点**：构建条件（软删 + enabled）→ 仓储一次或两次查询 → 合并回落字段 → 组装 QueryModel（无写库）。

**App 回落医院根（BR-DOC-KIND-006）**：若本科 `listEnabledOptionsByOrgId` 为空，由 **应用层** 解析上级 `HOSPITAL` 节点再调一次本方法；域服务不解析组织树。

---

## 6. 不变式映射（DM §7）

| BR 编号 | 实现策略摘要 |
| ------- | ------------ |
| `BR-DOC-KIND-001` | `existsByTenantIdAndCodeAndIsDeletedFalse`；更新排除自身；`TC-DM-DOC-002-BR-001` |
| `BR-DOC-KIND-002` | `existsByTenantIdAndUiKeyAndIsDeletedFalse`；`TC-DM-DOC-002-BR-002` |
| `BR-DOC-KIND-003` | `existsByTenantIdAndOrgIdAndDocKindCodeAndIsDeletedFalse`；`TC-DM-DOC-002-BR-003` |
| `BR-DOC-KIND-004` | upsert 前定义须存在未删；**新挂或改挂 code** 时另须 `enabled=true`；`TC-DM-DOC-002-BR-004` |
| `BR-DOC-KIND-005` | `isDefault=true` 时先清同 org 其它默认再保存；`TC-DM-DOC-002-BR-005` |
| `BR-DOC-KIND-006` | App 层 org → 可选回落 HOSPITAL；域只按传入 `orgId` 查；`TC-DM-DOC-002-BR-006`（App 测） |
| `BR-DOC-KIND-007` | upsertDef 时校验 code ∈ 业务枚举白名单（首期 NursingDocKindEnum）；可 App Pre 或域内校验器；`TC-DM-DOC-002-BR-007` |
| `BR-DOC-KIND-008` | `uiKey` 禁止含 `/`、`\`、`.vue`；`assertCodeAndUiKeyShape`；`TC-DM-DOC-002-BR-008` |
| `BR-DOC-KIND-009` | 写 VitalSign 护理单时 App Gate：docKind ∈ `listEnabledOptionsByOrgId`；不在本 DomainService；`TC-AS-IP-NUR-014-*` |

---

## 7. 事件契约与触发规则（DM §5）

| 事件类名 | 事件类包路径 | 最小载荷 | 触发方法 |
| -------- | ------------ | -------- | -------- |
| `DocKindDefEditedEvent`（规划） | `…share.events.document.dockind` | `aggregateId`、`code`、`operation`、`operatorId` | upsertDef / setDefEnabled / softDeleteDef |
| `DocKindDefOrgEditedEvent`（规划） | 同上 | `aggregateId`、`orgId`、`docKindCode`、`operation`、`operatorId` | upsertOrgEnablement / setOrgEnablementEnabled / softDeleteOrgEnablement |

**发布时机**：若实现则 **beforeCommit**。首期允许不发事件。

---

## 8. 删除与可见性契约

- 删除默认逻辑删除，禁止物理删除。
- 已删除记录不参与默认查询与 init options。
- 更新/启停/软删前须校验行存在且未删。

---

## 9. 框架优先适配规则

- 复用框架软删、审计、工作单元；不重复造轮子。
- Repository 仅接口；唯一性用派生方法或 Specification。
- 事件直接在服务内构造发布（若启用），不引入事件工厂薄封装。

---

## 10. 生成与验收清单

- [ ] §4 字段表与 DM §3 字段全集一一对齐
- [ ] §5.1 写方法与 DM §6.1 规划白名单一致
- [ ] §5.2 读方法与 §4.6 QueryModel 一一对应
- [ ] §6 BR 映射与单测绑定已覆盖
- [ ] Flyway：`doc_kind_def` / `doc_kind_def_org` + 唯一索引
- [ ] 无占位措辞、无 YAML/front matter

---

## 11. 单次会话代码生成门禁（DoD）

### 11.1 前置输入

- 锁定 DM：`DM-DOC-002-DocKind-单据种类配置.md`
- 本 SDD 与包规则 `com.zxplat.domain.document.dockind`
- 首期枚举白名单：`NursingDocKindEnum`

### 11.2 DoD

- 双实体 + 双仓储 + DomainService/QueryService 编译通过
- BR-001～005、008 有域测；006/009 有 App 测或清单注明外置
- init 联调：options 回落 label/uiKey 正确

### 11.3 失败处理

- DM/实现冲突先回退文档
- 组织树回落策略不明确时停止猜实现，先定 §9.1 粒度

---

## 定稿检查清单（可打勾）

- [x] 章节结构符合金骨架
- [x] 双表实体字段与 DM 对齐
- [x] 写/读白名单与 QueryModel 齐全（规划可实施）
- [x] BR 与事件契约已落地（事件可首期空）
- [x] 正文无 YAML 元数据

---

## 定稿评分（百分制）

| 维度 | 分值 | 自评 |
| ---- | ---- | ---- |
| 输入完整性 | 20 | 20 |
| 方法白名单对齐 | 25 | 23（规划尚未落代码） |
| 不变式映射 | 20 | 19 |
| 事件契约 | 15 | 12（规划可选） |
| 软删与框架一致 | 10 | 10 |
| 去重与无歧义 | 10 | 10 |
| **总分** | **100** | **94（可进入代码会话；事件可延后）** |

---

## 12. 与 DM 同步记录

| 日期 | 摘要 |
| --- | --- |
| **2026-11-28** | **v1.0**：初版 SDD；对齐 DM-DOC-002 v1.0；双表 / org 关联 / ui_key；挂 AS-IP-NUR-014 init 为 App 职责 |

---

**本 SDD 正文结束。**
