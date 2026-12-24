# 门诊日志 · 应用服务详细设计（SDD）

> **编码**：AS-RPT-016-SDD · **版本**：v1.3 · **日期**：2026-10-27  
> **编排权威**：`AS-RPT-016-门诊日志.md`（v1.3）  
> **实现阶段口径**：**当前已上线范围**（领域 Gap 已关闭；`OutpatientLogReportAppService` IF-RPT-OPL-01～03 + 菜单 V17 已落地）

---

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| **模块** | 报表中心 · 门诊日志 |
| **边界** | IF-RPT-OPL-01～03：初始化、明细分页、导出；**纯读** |
| **编排权威** | AS-RPT-016 §2、§4 |
| **方法权威** | `EncounterQueryService#pageOutpatientLogReport`；主数据科室/医生下拉 |
| **严格对齐** | IF 不得增删改号 |
| **实现阶段口径** | **当前已上线范围** |

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| **字段口径** | 与 AS-OP-DOR-012 产品全集一致；雪花 ID `String` |
| **院点列** | 前端裁剪；后端行含全集 |
| **QueryService 口径** | 明细分页条件推到 `EncounterQueryService` |
| **事务口径** | 无写 |
| **HTTP** | `POST /api/app/outpatientLogReport/{methodName}` |

---

## 2. 代码结构

### 2.1 包路径（类级清单）

```text
zxplat-application/src/main/java/com/zxplat/application/report/outpatientlog/
  service/OutpatientLogReportAppService.java
  request/LoadOutpatientLogReportPageInitRequest.java
  request/PageOutpatientLogReportRequest.java
  request/ExportOutpatientLogReportRequest.java
  response/LoadOutpatientLogReportPageInitResponse.java
  response/PageOutpatientLogReportResponse.java
  response/ExportOutpatientLogReportResponse.java
  dto/OutpatientLogReportRowDto.java
  mapper/OutpatientLogReportMapper.java
  mapper/OutpatientLogReportMapperImpl.java
  support/OutpatientLogReportQuerySupport.java
  support/OutpatientLogReportEnricher.java
```

### 2.2 依赖注入表

| 依赖 | 用途 |
| --- | --- |
| `EncounterQueryService` | `pageOutpatientLogReport` |
| `OrganizationQueryService` / 科室选项装配 | 初始化科室 |
| `PractitionerQueryService` / 医生选项 | 初始化医生 |
| `AnnotatedExcelExporter`（或院内报表导出组件） | 导出 |
| `OutpatientLogReportMapper` | 行装配 |

### 2.3 枚举、字典与值集（DM 与代码可追溯）

| 类别 | 代码实现锚点 | DM 追溯锚点 | 说明 |
| --- | --- | --- | --- |
| 初复诊 | `OutpatientLogReportRowDto.firstEnum` | `DM-ADM-002` §3.1 `first_enum` | 只读展示 |
| 发病日期文本 | `OutpatientLogReportRowDto.onsetText` | `DM-ADM-002` §3.1 `onset_text` | 已落地 |
| 治疗方法 | `OutpatientLogReportRowDto.treatmentMethod` | `DM-ADM-002` §3.1 | 已落地 |
| 健康指导 | `OutpatientLogReportRowDto.healthGuidance` | `DM-ADM-002` §3.1 | 已落地 |
| 险种 | `OutpatientLogReportRowDto.insutype` | `DM-ADM-009` `insutype` | 人群分类 |
| 就诊类别 | 过滤 `EncounterClass.AMB` | `DM-ADM-002` §4.1 | 仅门诊 |

### 2.4 领域方法白名单

| 类型 | 方法 | 用于 IF |
| --- | --- | --- |
| `EncounterQueryService` | `pageOutpatientLogReport` | 02、03 |
| 科室/医生选项加载 | 初始化下拉（与挂号明细报表同口径组件） | 01 |
| `OutpatientLogReportMapper` | `toRowDto` / `toPageResponse` | 02、03 |
| `AnnotatedExcelExporter` | `export` | 03 |

---

## 3. 按接口 ID 命名展开

> 先读各 IF「领域编排序列」，按序号执行。

### 3.1 应用服务接口（方法白名单）

| IF | 应用服务方法（英文） | 中文方法名 | HTTP |
| --- | --- | --- | --- |
| IF-RPT-OPL-01 | `loadOutpatientLogReportPageInit` | 门诊日志报表初始化 | `POST /api/app/outpatientLogReport/loadOutpatientLogReportPageInit` |
| IF-RPT-OPL-02 | `pageOutpatientLogReport` | 门诊日志明细分页 | `POST /api/app/outpatientLogReport/pageOutpatientLogReport` |
| IF-RPT-OPL-03 | `exportOutpatientLogReport` | 门诊日志导出 | `POST /api/app/outpatientLogReport/exportOutpatientLogReport` |

### 3.1.1 编排约定（应用层如何实现 AS §4）

| 阶段 | 含义 | 失败时 |
| --- | --- | --- |
| **Gate** | 登录/参数 | 中止 |
| **Pre** | 只读查询 | 抛业务异常 |
| **Cmd** | —（本报表无写） | — |
| **Asm** | Mapper / 导出 | — |

### 3.2 IF-RPT-OPL-01 `loadOutpatientLogReportPageInit`（门诊日志报表初始化）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| （可空） | — | 否 | 无强制入参；可带机构上下文 |

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `defaultDateFrom` | String | 默认开始日 |
| `defaultDateTo` | String | 默认结束日 |
| `organizationOptions` | List\<OptionDto\> | 科室（公共库 OptionDto） |
| `practitionerOptions` | List\<OptionDto\> | 医生 |

#### 关键校验

- 登录租户有效。

#### 失败码口径

| 码 | 条件 |
| --- | --- |
| EX-RPT-OPL-101 | 初始化失败 |

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | — | 登录 | — |
| 2 | Pre | 科室选项加载 | 门诊科室 | 只读 |
| 3 | Pre | 医生选项加载 | 可级联科室 | 只读 |
| 4 | Asm | — | 默认当日窗 | Response |

### 3.3 IF-RPT-OPL-02 `pageOutpatientLogReport`（门诊日志明细分页）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `dateFrom` | String | 是 | 业务日起 |
| `dateTo` | String | 是 | 业务日止 |
| `organizationId` | String | 否 | 科室 |
| `practitionerId` | String | 否 | 接诊医生 |
| `pageNo` | Integer | 是 | 页码 |
| `pageSize` | Integer | 是 | 页大小 |

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `total` | Long | 总数 |
| `rows` | List\<OutpatientLogReportRowDto\> | 行 |

#### OutpatientLogReportRowDto

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `encounterId` | String | 就诊 ID |
| `visitDate` | String | 就诊日期 |
| `patientName` | String | 姓名 |
| `genderEnumText` | String | 性别 |
| `ageText` | String | 年龄 |
| `idCard` | String | 证件号 |
| `prfsEnumText` | String | 职业 |
| `populationCategoryText` | String | 人群分类 |
| `address` | String | 现住址（主档优先；空则回落参保地中文名，BR-RPT-OPL-006） |
| `phone` | String | 电话 |
| `onsetText` | String | 发病日期 |
| `firstEnumText` | String | 初诊/复诊 |
| `preliminaryDiagnosis` | String | 初步诊断 |
| `treatmentMethod` | String | 治疗方法 |
| `healthGuidance` | String | 健康指导 |
| `doctorName` | String | 医师 |
| `organizationName` | String | 科室 |

#### 关键校验

- 日期合法且 from≤to。

#### 失败码口径

| 码 | 条件 |
| --- | --- |
| EX-RPT-OPL-102 | 日期非法 |
| EX-RPT-OPL-103 | 查询失败 |

#### Mapper 接口方法签名

- `toRowDto(OutpatientLogReportQueryModel): OutpatientLogReportRowDto`
- `toPageResponse(PageResult\<OutpatientLogReportQueryModel\>): PageOutpatientLogReportResponse`

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | — | 日期/分页 | 非法 → EX-RPT-OPL-102 |
| 2 | Pre | `EncounterQueryService#pageOutpatientLogReport` | AMB + 业务日 + 可选科室/医生 | **仅读路径**；不写 first_enum |
| 3 | Asm | `OutpatientLogReportMapper#toPageResponse` | ② | Response |

### 3.4 IF-RPT-OPL-03 `exportOutpatientLogReport`（门诊日志导出）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| （同分页筛选） | — | 是 | `dateFrom`/`dateTo` 等 |
| `exportColumns` | List\<String\> | 否 | 前端院点列裁剪 |

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| （文件流 / 导出句柄） | — | 与院内报表导出惯例一致 |

#### 关键校验

- 同 02；行数不超过导出上限。

#### 失败码口径

| 码 | 条件 |
| --- | --- |
| EX-RPT-OPL-104 | 导出失败 |

#### Mapper 接口方法签名

- 复用 `toRowDto`

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | — | 筛选 | 同 02 |
| 2 | Pre | `EncounterQueryService#pageOutpatientLogReport` | 翻页至上限 | 仅读；可循环翻页 |
| 3 | Asm | `AnnotatedExcelExporter#export` | 行 + exportColumns | 生成文件 |

---

## 4. QueryService 与领域事件

无写事件。读侧以 `pageOutpatientLogReport` 为准；跨聚合 enrich（患者名、险种文案、主诊名）在 QueryModel 或 App Asm 完成，**禁止**报表写库。

---

## 5. 写库顺序（核心写接口视角）

### 5.1 Cmd 落库顺序一览

无写。

### 5.2 事务边界 / 失败回滚

只读查询；无事务写。

---

## 6. 非功能性需求实现（收敛为承诺表）

### 6.1 幂等性

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| 只读查询天然幂等 | §3.3 |

### 6.2 并发控制

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| 无写锁 | — |

### 6.3 重试与容错

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| 查询/导出失败可重试 | §3.3 / §3.4 |

### 6.4 数据脱敏

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| 证件/电话按报表脱敏惯例 | Asm |

### 6.5 审计日志

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| 导出操作可记访问审计（院内惯例） | §3.4 |

---

## 7. 测试要点

### 7.1 功能测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 日窗分页字段齐全 | 集成 | App | P0 |
| 科室/医生筛 | 集成 | App | P0 |
| 导出列裁剪 | 集成 | App | P1 |

### 7.2 非功能测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 日窗 ≤2s | 性能 | 压测 | P1 |

### 7.3 查询结果一致性

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 与医生站已保存扩展字段一致 | 集成 | App | P0 |

### 7.4 集成测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 菜单 ReportCenterRoot 挂载 | 集成 | 手工 | P1 |

### 7.5 测试缺口跟踪

| 项 | 说明 |
| --- | --- |
| QS/字段 Gap 未关闭 | 分页用例 blocked |

---

## 8. 变更历史

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| v1.3 | 2026-10-27 | BR-RPT-OPL-006：`OutpatientLogReportEnricher` 主档住址空时参保地回显 |
| v1.2 | 2026-10-26 | 应用层 IF-RPT-OPL-01～03 + V17 菜单已落地；口径改为当前已上线 |
| v1.1 | 2026-10-26 | 领域 Gap 已关闭；`pageOutpatientLogReport` 可编排 |
| v1.0 | 2026-10-26 | 首版目标态：IF-RPT-OPL-01～03 只读 |
