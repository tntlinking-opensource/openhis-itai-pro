# ZXPlat web-ele UI 产品规范（骨架）

> 应用：`apps/web-ele`（不含 teal）  
> 原则：**按真实使用场景分模块出产品规范** → 再收敛一份**总体规范**约束全产品。  
> 状态：骨架已搭，正文待填。本期不含体检 / 医技 / 手术麻醉 / 病案 / 预约等。

## 文档关系

```text
00-总体规范.md              ← 全产品硬约束（壳、按钮、状态、密度、表格…）
style-baseline/*.md         ← 总体样式基线细则（色彩 / 字体 / …）
modules/*.md                ← 各岗位/工作站场景规范（布局、主路径、上下文）
病历/*.md                   ← 病历专题（模版设计器等，不挤进岗位模块序号）
现有 frontend Skills        ← 成码落地（codegen / 页面类型 / 院点打包…）
```

- **总体规范**：跨模块必须统一的交互与视觉契约；模块规范不得与之冲突。
- **样式基线**：视觉 Token 级细则；由总体规范 §10 引用。**与 Skill 冲突时以本目录 / style-baseline 为准**。
- **模块规范**：只写本岗位场景差异（壳变体、主 CTA、上下文字段、关键路径）。
- **病历专题**：病历模版 / 画布编辑器等专项交互，落在 `病历/`，不占用 `modules/01–10` 序号。
- **Skills**：成码落地（结构、API、页面类型架构等）；**不另立视觉权威**；列表/表单/按钮皮以 style-baseline 为准。
- **Cursor 规则**：`.cursor/rules/ui-style-baseline-before-codegen.mdc`（`alwaysApply`）— 生成/改 UI 前必须先读 style-baseline。

### 样式基线进度

| 章 | 文档 | 状态 |
|----|------|------|
| 色彩 | [style-baseline/01-色彩.md](./style-baseline/01-色彩.md) | 正文已定（三主题色相、复杂站上限为缺口） |
| 字体 | [style-baseline/02-字体.md](./style-baseline/02-字体.md) | 正文已定 |
| 布局 / 分辨率 | [style-baseline/03-布局.md](./style-baseline/03-布局.md) | 正文已定（壳留分册） |
| 间距 | [style-baseline/04-间距.md](./style-baseline/04-间距.md) | 正文已定 |
| 对齐 | [style-baseline/05-对齐.md](./style-baseline/05-对齐.md) | 正文已定 |
| 图标 | [style-baseline/06-图标.md](./style-baseline/06-图标.md) | 正文已定（跟默认） |
| 阴影 | [style-baseline/07-阴影.md](./style-baseline/07-阴影.md) | 正文已定（跟默认） |
| 数据列表 | [style-baseline/08-数据列表.md](./style-baseline/08-数据列表.md) | 结构/行为已收口；各类型细样式待定；L5 延期 |

## 本期模块清单（10）

| 序号 | 模块 | 文档 | 代码锚点（主） |
|------|------|------|----------------|
| 00 | 总体规范 | [00-总体规范.md](./00-总体规范.md) | — |
| — | 参照与维度草案 | [00-总体规范-参照与维度.md](./00-总体规范-参照与维度.md) | 权威标准选型 + D0–D15 |
| 01 | 基础信息 | [modules/01-基础信息.md](./modules/01-基础信息.md) | `views/basic/**` |
| 02 | 系统配置 | [modules/02-系统配置.md](./modules/02-系统配置.md) | `views/system/**`, `views/config/**` |
| 03 | 门诊医生 | [modules/03-门诊医生.md](./modules/03-门诊医生.md) | `views/outpatient/doctor-station/**` |
| 04 | 住院医生 | [modules/04-住院医生.md](./modules/04-住院医生.md) | `views/inpatient/doctor-station/**` |
| 05 | 门诊护士 | [modules/05-门诊护士.md](./modules/05-门诊护士.md) | `views/outpatient/nurse-station/**` |
| 06 | 住院护士 | [modules/06-住院护士.md](./modules/06-住院护士.md) | `views/inpatient/nurse-station/**` |
| 07 | 收费处 | [modules/07-收费处.md](./modules/07-收费处.md) | `views/outpatient/charge/**`, `views/inpatient/charge/**` |
| 08 | 药房发退药 | [modules/08-药房发退药.md](./modules/08-药房发退药.md) | `views/*/dispense`, `views/*/return-medicine`, 药房日结 |
| 09 | 院内库房流转 | [modules/09-院内库房流转.md](./modules/09-院内库房流转.md) | `views/inventory/**` |
| 10 | 报表 | [modules/10-报表.md](./modules/10-报表.md) | `views/report/**` |

## 病历专题

| 文档 | 说明 | 代码锚点 |
|------|------|----------|
| [病历/病历元数据.md](./病历/病历元数据.md) | 元数据总览：定义 / 插入 / 填值 / 边界 | `emr-canvas`、`metadata-field`、`encounter-metadata` |
| [病历/病历模版元数据快捷插入.md](./病历/病历模版元数据快捷插入.md) | 模版设计器 F2 快捷插元数据 | `emr-canvas` / `emr-canvas-template` |

## 建议填写顺序

1. 先粗填各 **模块**「用户 / 场景 / 页面清单 / 主路径」（产品视角）  
2. 再填 **00-总体规范** 的硬约束（从模块共性抽象）  
3. 回填各模块「壳选型 / 主 CTA / 与总规范差异」  
4. 成码时再对齐 `frontend-codegen` / `frontend-page-type-and-style-standards`（视觉仍以 style-baseline 为准）  

## 模块文档统一章节（勿随意增删一级标题）

各 `modules/*.md` 一级结构固定，便于横向对比；空节保留，用「待填」标记。
