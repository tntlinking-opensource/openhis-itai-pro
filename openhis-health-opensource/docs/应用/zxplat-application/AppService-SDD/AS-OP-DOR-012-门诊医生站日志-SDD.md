# 门诊医生站 · 日志 · 应用服务详细设计（SDD）

> **编码**：AS-OP-DOR-012-SDD · **版本**：v1.5 · **日期**：2026-10-27  
> **编排权威**：`AS-OP-DOR-012-门诊医生站日志.md`（v1.4）  
> **实现阶段口径**：**当前已上线范围**（领域 Gap 已关闭；`DoctorStationOutpatientLogAppService` IF-DOR-40/41 已落地）

---

## 1. 实现边界

### 1.1 目标与边界

| 项 | 内容 |
| --- | --- |
| **模块** | 门诊医生站 · 日志 |
| **边界** | IF-DOR-40 加载；IF-DOR-41 保存（患者回写 + 就诊扩展 + 初步诊断对齐） |
| **编排权威** | AS-OP-DOR-012 §2、§4 |
| **方法权威** | `DM-ADM-001` §6.1.2；`DM-ADM-002` §6（`ensureOutpatientFirstEnum` / `saveOutpatientLog` / `getOutpatientLogByEncounterId`）；诊断保存对齐 `AS-OP-DOR-002` |
| **严格对齐** | IF-DOR-40～41 不得增删改号 |
| **实现阶段口径** | **当前已上线范围** |

### 1.2 术语口径

| 项 | 约定 |
| --- | --- |
| **字段口径** | 雪花 ID 一律 `String` 入参；`firstEnum`：`1`=初诊、`0`=复诊（术语 `fstdiag`） |
| **发病日期** | `onsetText`：`String`，可为 `yyyy-MM-dd` 或自由文本 |
| **院点必填** | Request 带 `requiredFieldKeys`（前端按院点可见列提交）；服务端仅校验列表内键非空 |
| **QueryService 口径** | 日志详情走 `EncounterQueryService#getOutpatientLogByEncounterId` |
| **事务口径** | IF-DOR-41 单事务：患者写 → 就诊扩展写 → 诊断对齐 |
| **HTTP** | `POST /api/app/doctorStationOutpatientLog/{methodName}` |

---

## 2. 代码结构

### 2.1 包路径（类级清单）

```text
zxplat-application/src/main/java/com/zxplat/application/outpatient/doctorstation/outpatientlog/
  service/DoctorStationOutpatientLogAppService.java
  request/GetOutpatientLogRequest.java
  request/SaveOutpatientLogRequest.java
  response/GetOutpatientLogResponse.java
  response/SaveOutpatientLogResponse.java
  dto/OutpatientLogDetailDto.java
  mapper/DoctorStationOutpatientLogMapper.java
  mapper/DoctorStationOutpatientLogMapperImpl.java
```

### 2.2 依赖注入表

| 依赖 | 用途 |
| --- | --- |
| `EncounterQueryService` | `getOutpatientLogByEncounterId`；复诊资格 `existsQualifyingHistoricalFollowUpPriorVisit` |
| `EncounterDomainService` | `ensureOutpatientFirstEnum`；`saveOutpatientLog` |
| `PatientQueryService` | 加载患者档案展示 |
| `PatientDomainService` | `modifyPatientProfile` |
| `DoctorStationDiagnosisAppService` 或就诊诊断领域写 | 初步诊断对齐（复用诊断全量保存能力） |
| `AccountQueryService` / 费用性质装配 | 人群分类 `insutype` 只读 |
| `InsuranceRegisterBenefitQueryExtension` | 就诊 → 参保地区划（读卡缓存 / 预结算）；现住址空时回显 |
| `InsurancePlatformDictDisplayExtension` | 参保地区划码 → 中文名（1901） |
| `DoctorStationOutpatientLogMapper` | DTO 装配 |

### 2.3 枚举、字典与值集（DM 与代码可追溯）

| 类别 | 代码实现锚点 | DM 追溯锚点 | 说明 |
| --- | --- | --- | --- |
| 初复诊 | `OutpatientLogDetailDto.firstEnum`；术语 `fstdiag`（`1`/`0`） | `DM-ADM-002` §3.1 `first_enum` | IF-DOR-40/41 |
| 发病日期文本 | `OutpatientLogDetailDto.onsetText`；列 `adm_encounter.onset_text`（V16） | `DM-ADM-002` §3.1 | 已落地 |
| 治疗方法 | `OutpatientLogDetailDto.treatmentMethod`；列 `treatment_method`（V16） | `DM-ADM-002` §3.1 | 已落地 |
| 健康指导 | `OutpatientLogDetailDto.healthGuidance`；列 `health_guidance`（V16） | `DM-ADM-002` §3.1 | 已落地 |
| 险种/人群分类 | `OutpatientLogDetailDto.populationCategoryText` ← `insutype` | `DM-ADM-009` §3 `insutype` | 只读 |
| 患者性别 | `SaveOutpatientLogRequest.genderEnum` | `DM-ADM-001` §3 `gender_enum` | 可回写 |
| 职业 | `SaveOutpatientLogRequest.prfsEnum` | `DM-ADM-001` §3 `prfs_enum` | 可回写 |

### 2.4 领域方法白名单

| 类型 | 方法 | 用于 IF |
| --- | --- | --- |
| `EncounterQueryService` | `getOutpatientLogByEncounterId` | 40、41 |
| `EncounterQueryService` | `existsQualifyingHistoricalFollowUpPriorVisit` | 40 |
| `EncounterDomainService` | `ensureOutpatientFirstEnum(EnsureOutpatientFirstEnumCommand)` | 40 |
| `EncounterDomainService` | `saveOutpatientLog(SaveOutpatientLogCommand)` | 41 |
| `PatientDomainService` | `modifyPatientProfile` | 41 |
| `PatientQueryService` | `getPatient`（或等价按 id 加载） | 40、41 |
| 诊断写（复用） | 门诊就诊诊断全量保存（对齐 AS-OP-DOR-002 IF-DOR-08） | 41 |
| `DoctorStationOutpatientLogMapper` | `toDetailDto` / `toSaveResponse` | 40、41 |

---

## 3. 按接口 ID 命名展开

> 先读各 IF「领域编排序列」，按序号执行。

### 3.1 应用服务接口（方法白名单）

| IF | 应用服务方法（英文） | 中文方法名 | HTTP |
| --- | --- | --- | --- |
| IF-DOR-40 | `loadOutpatientLog` | 加载门诊日志（含空初复诊写；禁用 get* 前缀以免只读事务） | `POST /api/app/doctorStationOutpatientLog/loadOutpatientLog` |
| IF-DOR-41 | `saveOutpatientLog` | 保存门诊日志 | `POST /api/app/doctorStationOutpatientLog/saveOutpatientLog` |

### 3.1.1 编排约定（应用层如何实现 AS §4）

| 阶段 | 含义 | 失败时 |
| --- | --- | --- |
| **Gate** | 权限 / 租户 / 参数门禁 | 不再调用后续步骤 |
| **Pre** | 写前只读：加载快照、状态与 BR 门禁 | 抛业务异常，**禁止进入 Cmd** |
| **Cmd** | 领域写 | 事务回滚见 §5 |
| **Asm** | Mapper 纯 DTO 装配 | — |

### 3.2 IF-DOR-40 `loadOutpatientLog`（加载门诊日志）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `encounterId` | String | 是 | 就诊主键 |
| `patientId` | String | 是 | 患者主键 |

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `detail` | `OutpatientLogDetailDto` | 日志详情 |

#### OutpatientLogDetailDto

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `encounterId` | String | 就诊 ID |
| `patientId` | String | 患者 ID |
| `visitDate` | String | 就诊日期展示（业务日） |
| `patientName` | String | 姓名 |
| `genderEnum` | String | 性别码 |
| `genderEnumText` | String | 性别文案 |
| `ageText` | String | 年龄展示 |
| `birthDate` | String | 出生日期（可编） |
| `idCard` | String | 身份证号 |
| `prfsEnum` | String | 职业码 |
| `prfsEnumText` | String | 职业文案 |
| `populationCategoryText` | String | 人群分类（险种展示，只读） |
| `insutype` | String | 险种码（只读） |
| `address` | String | 现住址（主档优先；空则按 BR-DOR-LOG-009 回落参保地中文名） |
| `phone` | String | 联系电话 |
| `onsetText` | String | 发病日期（文本） |
| `firstEnum` | String | `1`/`0` |
| `firstEnumText` | String | 初诊/复诊 |
| `preliminaryDiagnosis` | String | 初步诊断（主诊名） |
| `conditionDefinitionId` | String | 主诊定义 ID（可空） |
| `treatmentMethod` | String | 治疗方法 |
| `healthGuidance` | String | 健康指导 |
| `doctorName` | String | 医师 |
| `organizationName` | String | 科室名（辅助） |

#### 关键校验

- `encounterId`/`patientId` 非空；就诊属当前患者。

#### 失败码口径

| 码 | 条件 |
| --- | --- |
| EX-DOR-LOG-101 | 未选就诊/患者或串患者 |
| EX-DOR-LOG-102 | 读失败 |

#### Mapper 接口方法签名

- `toDetailDto(OutpatientLogQueryModel, PatientProfileSnapshot, String populationCategoryText, String doctorName): OutpatientLogDetailDto`

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | — | encounterId/patientId | 非空校验 |
| 2 | Pre | `EncounterQueryService#getOutpatientLogByEncounterId` | encounterId | 仅读路径主装 |
| 3 | Pre | `PatientQueryService#getPatient`（或等价） | patientId | 人口学 |
| 4 | Pre | 账户/险种装配 | encounterId | 人群分类只读；无账户则空 |
| 5 | Pre | — | firstEnum | 若 `firstEnum` **非空** → 跳至 8 |
| 6 | Pre | `EncounterQueryService#existsQualifyingHistoricalFollowUpPriorVisit` | 同科室窗 | 仅 firstEnum 空时；有资格→复诊`0`，否则初诊`1` |
| 7 | Cmd | `EncounterDomainService#ensureOutpatientFirstEnum(EnsureOutpatientFirstEnumCommand)` | encounterId + 判定值 | **写库点**；仅空时执行 |
| 8 | Asm | `DoctorStationOutpatientLogMapper#toDetailDto` | ①②④⑦ | 装配 Response |
| 9 | Asm | 现住址空 → `mapInsuplcAdmdvsByEncounterIds` + 1901 label | encounterId | BR-DOR-LOG-009；主档非空跳过 |

---

### 3.3 IF-DOR-41 `saveOutpatientLog`（保存门诊日志）

#### Request

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `encounterId` | String | 是 | 就诊 ID |
| `patientId` | String | 是 | 患者 ID |
| `requiredFieldKeys` | List\<String\> | 是 | 当前院点可见**可写**字段键（不含就诊日期/年龄/人群分类/医师等只读派生列） |
| `patientName` | String | 条件 | 姓名 |
| `genderEnum` | String | 条件 | 性别 |
| `birthDate` | String | 条件 | 生日（年龄派生） |
| `idCard` | String | 条件 | 身份证 |
| `prfsEnum` | String | 条件 | 职业 |
| `address` | String | 条件 | 现住址（保存回写主档；加载时可能已由参保地回显填入） |
| `phone` | String | 条件 | 电话 |
| `onsetText` | String | 条件 | 发病日期文本 |
| `firstEnum` | String | 条件 | `1`/`0` |
| `preliminaryDiagnosis` | String | 条件 | 初步诊断名 |
| `conditionDefinitionId` | String | 否 | 有则按定义挂诊断 |
| `treatmentMethod` | String | 条件 | 治疗方法 |
| `healthGuidance` | String | 条件 | 健康指导 |

> 「条件」= 若出现在 `requiredFieldKeys` 则必填。**禁止**接收改写 `insutype`/人群分类。

#### Response

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `detail` | `OutpatientLogDetailDto` | 保存后详情 |

#### 关键校验

- Gate：必填键集合内字段非空；`firstEnum` 仅允许 `1`/`0`。
- BR-DOR-LOG-004：忽略任何险种入参。

#### 失败码口径

| 码 | 条件 |
| --- | --- |
| EX-DOR-LOG-101 | 未选就诊/患者 |
| EX-DOR-LOG-103 | 可见必填缺失 |
| EX-DOR-LOG-104 | 患者主档校验失败 |
| EX-DOR-LOG-105 | 保存失败 |

#### Mapper 接口方法签名

- `toSaveResponse(OutpatientLogDetailDto): SaveOutpatientLogResponse`

#### 领域编排序列（严格顺序）

| 序号 | 阶段 | 调用 | 输入要点 | 说明 |
| --- | --- | --- | --- | --- |
| 1 | Gate | — | requiredFieldKeys | 可见必填校验 |
| 2 | Pre | `EncounterQueryService#getOutpatientLogByEncounterId` | encounterId | 串患者/存在性 |
| 3 | Cmd | `PatientDomainService#modifyPatientProfile` | 可改人口学 | **写库点1**；若患者字段相对库无变更则**跳过**本步 |
| 4 | Cmd | `EncounterDomainService#saveOutpatientLog(SaveOutpatientLogCommand)` | onset/treatment/guidance/firstEnum | **写库点2**；医生显式 `firstEnum` 直接落库 |
| 5 | Cmd | 门诊诊断全量保存（复用 IF-DOR-08 能力） | preliminaryDiagnosis / definitionId | **写库点3**；无文案且无定义则跳过；仅文案且无主诊且无定义 → EX-DOR-LOG-105 |
| 6 | Pre | `EncounterQueryService#getOutpatientLogByEncounterId` | encounterId | 刷新 |
| 7 | Asm | `DoctorStationOutpatientLogMapper#toDetailDto` | ⑥ | Response |

---

## 4. QueryService 与领域事件

| 写事件/写操作 | 读侧刷新 |
| --- | --- |
| `ensureOutpatientFirstEnum` / `saveOutpatientLog` | 重读 `getOutpatientLogByEncounterId` |
| `modifyPatientProfile` → `PatientProfileModifiedEvent` | 患者头信息 / 本详情重装 |
| 诊断全量保存 | 诊断 Tab 与本详情 `preliminaryDiagnosis` |

---

## 5. 写库顺序（核心写接口视角）

### 5.1 Cmd 落库顺序一览

| IF | App 方法 | Cmd 序号 | 调用 | 聚合顺序 |
| --- | --- | --- | --- | --- |
| IF-DOR-40 | `loadOutpatientLog` | 7 | `ensureOutpatientFirstEnum` | Encounter |
| IF-DOR-41 | `saveOutpatientLog` | 3→4→5 | Patient → Encounter → Diagnosis | 同上 |

### 5.2 事务边界 / 失败回滚

| IF | 事务 | 失败 |
| --- | --- | --- |
| IF-DOR-40 | 仅步骤 7 写时短事务 | 判定写失败 → EX-DOR-LOG-102 |
| IF-DOR-41 | 步骤 3～5 同一应用事务 | 任一步失败整单回滚 |

---

## 6. 非功能性需求实现（收敛为承诺表）

### 6.1 幂等性

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| `ensureOutpatientFirstEnum` 仅空写 | §3.2 序号 5～7 |
| `saveOutpatientLog` 同值覆盖 | §3.3 序号 4 |

### 6.2 并发控制

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| 就诊乐观锁/聚合加载后写（实现与 Encounter 惯例一致） | §3.3 序号 4 |

### 6.3 重试与容错

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| 读失败可重试；校验失败不可重试 | §3.2 / §3.3 失败码 |

### 6.4 数据脱敏

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| 身份证/电话按院内列表既有展示策略 | Asm |

### 6.5 审计日志

| 代码位置（必须） | 关联步骤 |
| --- | --- |
| BaseAudited 字段随聚合写 | §3.3 序号 3～4 |

---

## 7. 测试要点

### 7.1 功能测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 空初复诊首次加载写一次 | 集成 | App | P0 |
| 已有初复诊不再重判 | 集成 | App | P0 |
| 国基/红旗 requiredFieldKeys 校验 | 集成 | App | P0 |
| 患者回写与诊断互带 | 集成 | App | P0 |

### 7.2 非功能测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 保存 ≤800ms | 性能 | 手工/压测 | P1 |

### 7.3 查询结果一致性

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 保存后再 get 字段一致 | 集成 | App | P0 |

### 7.4 集成测试

| 用例 | 层级 | 自动化归属 | 优先级 |
| --- | --- | --- | --- |
| 与诊断 Tab 互带 | 集成 | App+UI | P0 |

### 7.5 测试缺口跟踪

| 项 | 说明 |
| --- | --- |
| Gap 未关闭前 | 扩展字段用例标记 blocked |

---

## 8. 变更历史

| 版本 | 日期 | 摘要 |
| --- | --- | --- |
| v1.5 | 2026-10-27 | BR-DOR-LOG-009：主档现住址空时参保地中文名回显；依赖 Benefit/Dict Extension |
| v1.4 | 2026-10-26 | IF-DOR-40 方法改名 `loadOutpatientLog`（避开 get* 只读事务切面） |
| v1.3 | 2026-10-26 | 可写列必填；仅文案无主诊无定义 → EX-DOR-LOG-105 |
| v1.2 | 2026-10-26 | 应用层 IF-DOR-40/41 已落地；口径改为当前已上线 |
| v1.1 | 2026-10-26 | 领域 Gap 已关闭（DM-ADM-002 v1.66）；白名单方法可落地 |
| v1.0 | 2026-10-26 | 首版目标态：IF-DOR-40/41；扩展字段与 QS 依赖 AS Gap |
