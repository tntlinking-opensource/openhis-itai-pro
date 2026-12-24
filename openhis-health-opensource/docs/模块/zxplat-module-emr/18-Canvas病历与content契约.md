# EMR Canvas 病历与 content 契约（现行）

> **状态**：现行真源（Canvas 唯一正文格式；无旧编辑器兼容/转换）  
> **前端**：`ZXPlat-UI/apps/web-ele/src/emr-canvas/**`（`@hufe921/canvas-editor`）  
> **后端**：`emr_document.content` / `emr_template.content` 为 TEXT JSON，语义为 Canvas 信封  
> **打印**：前端 Canvas `executePrint` / hiprint；**已移除**服务端 OpenPDF

---

## 1. 存盘信封（唯一格式）

前端存盘 / 打开统一使用：

```json
{
  "engine": "canvas-editor",
  "schema": "v1",
  "data": {
    "header": [],
    "main": [],
    "footer": []
  }
}
```

| 字段 | 说明 |
|------|------|
| `engine` | 固定 `canvas-editor`（见前端 `CANVAS_ENGINE`） |
| `schema` | 当前 `v1` |
| `data` | `@hufe921/canvas-editor` 的 `IEditorData`：`header` / `main` / `footer` 元素数组 |

序列化入口：`serializeCanvasContent` / `wrapCanvasPayload`（`#/emr-canvas/utils/emr-content`）。  
医生站打包：`packCanvasTabContent`（`#/emr-canvas/station-bridge`）。

非 Canvas 信封：前端打开为空白纸（门诊病历可回落门诊预设）；**不做**旧格式转换。

---

## 2. 结构化字段

| 概念 | 现行（Canvas） |
|------|----------------|
| 可填槽位 | 元素 `type=control`，绑定 `control.conceptId` |
| 元数据 | `fieldKey` ≡ 控件 `conceptId`（`meta(fieldKey, …)`） |
| 回填 | `command.executeSetControlValueList([{ conceptId, value }])`（`applyMetadataValues`） |
| 主诉等业务槽 | 模板控件的 `conceptId`（如诊断/主诉约定名） |

**保证结构化的原则**：AI / 外部系统只按 **已声明的 `conceptId` 填槽**，禁止用自由文本整篇替换 `content`。

服务端若需通读 Canvas，应立「按 `conceptId` 遍历 control」解析器；勿假定根节点 `type=doc`。

---

## 3. 打印

- 编辑器纸面：`CanvasEmrEditor` → `executePrint`  
- 业务单/套打：hiprint  
- 服务端 `EmrPdfRenderer` / `generatePdf` / `mergePdf`：**已移除**

---

## 4. 相关代码索引

| 能力 | 位置 |
|------|------|
| 信封判定 / 序列化 | `emr-canvas/utils/emr-content.ts` |
| 医生站打开/打包 | `emr-canvas/station-bridge.ts` |
| 元数据按 conceptId 写入 | `emr-canvas/utils/apply-metadata.ts` |
| 控件构建 | `emr-canvas/utils/canvas-controls.ts`、`templates/canvas-kit.ts` |
| 编辑器壳 | `emr-canvas/components/CanvasEmrEditor.vue` |

---

## 5. 变更记录

| 版本 | 日期 | 说明 |
|------|------|------|
| v1.0 | 2026-11-16 | 冻结现行 Canvas 信封与 conceptId 结构化口径 |
| v1.1 | 2026-11-23 | 移除旧编辑器转换/兼容；非 Canvas 打开为空白纸 |
