/** canvas-editor 存盘信封 */

import type { IEditorData } from '@hufe921/canvas-editor';

import {
  getEmrMetadataAllowDeleteMap,
  getEmrMetadataEditableMap,
  getEmrMetadataRequiredMap,
} from '#/emr-canvas/composables/use-emr-metadata-catalog';
import { EMR_LETTERHEAD_ID } from '#/emr-canvas/templates/canvas-kit';
import {
  applyControlChromeInElements,
  applyMetadataAllowDeleteInElements,
  applyMetadataEditableInElements,
  applyMetadataRequiredInElements,
  clearMetadataRuntimeLocksInElements,
} from '#/emr-canvas/utils/canvas-controls';

export const CANVAS_ENGINE = 'canvas-editor';

export interface CanvasEditorPayload {
  engine: typeof CANVAS_ENGINE;
  schema: 'v1';
  data: IEditorData;
}

/**
 * 空白正文必须是 []。
 * canvas-editor 打开时会强制在正文前再补一个换行；若这里再放一个 \n，纸面上就是两行空行。
 */
function emptyMain(): IEditorData['main'] {
  return [];
}

/** 只有换行、没有字、表、控件的正文，按空白处理，避免旧默认 \n 打开后又多出一行 */
function isBlankMain(main: IEditorData['main']): boolean {
  if (!main.length) return true;
  for (const el of main) {
    if (el.type && el.type !== 'text') return false;
    if (el.trList || el.control || el.valueList) return false;
    const value = el.value ?? '';
    if (value !== '' && value !== '\n' && value !== '\r\n' && value !== '\u200B') return false;
  }
  return true;
}

/** 页眉/正文/页脚都无业务内容时视为空白纸（假 dirty 草稿判断用） */
export function isBlankCanvasData(data: IEditorData | null | undefined): boolean {
  if (!data) return true;
  return isBlankMain(data.main ?? []) && isBlankMain(data.header ?? []) && isBlankMain(data.footer ?? []);
}

/** 空白纸面；页眉不写业务占位 */
export function emptyCanvasData(): IEditorData {
  return {
    header: [],
    main: emptyMain(),
    footer: [],
  };
}

/** 模板管理新建：空白纸（页眉/正文/页脚都不预填；页眉由设计器自行插入） */
export function defaultCanvasTemplateData(_documentTitle?: string): IEditorData {
  return emptyCanvasData();
}

export interface ToPlainEditorDataOptions {
  /**
   * 写病历运行时：不可删 + 只读锁。
   * 模版设计：false，清掉删/只读锁（可自由改槽）；必填红/绿点两边都按目录回填。
   */
  enforceMetadataRuntimeLocks?: boolean;
}

/** 去掉 Vue Proxy，canvas-editor 内部 structuredClone 才能过 */
export function toPlainEditorData(
  data: IEditorData | undefined,
  options?: ToPlainEditorDataOptions,
): IEditorData {
  const source = data ?? emptyCanvasData();
  const cloned = JSON.parse(JSON.stringify(source)) as IEditorData;
  if (!Array.isArray(cloned.main) || isBlankMain(cloned.main)) {
    cloned.main = emptyMain();
  }
  cloned.header = Array.isArray(cloned.header) ? cloned.header : [];
  cloned.footer = Array.isArray(cloned.footer) ? cloned.footer : [];
  applyControlChromeInElements(cloned.header);
  applyControlChromeInElements(cloned.main);
  applyControlChromeInElements(cloned.footer);
  // 必填点：模版设计 / 写病历都按目录回填（设计时也要看见红绿点）
  const requiredByKey = getEmrMetadataRequiredMap();
  applyMetadataRequiredInElements(cloned.header, requiredByKey);
  applyMetadataRequiredInElements(cloned.main, requiredByKey);
  applyMetadataRequiredInElements(cloned.footer, requiredByKey);
  if (options?.enforceMetadataRuntimeLocks) {
    const allowDeleteByKey = getEmrMetadataAllowDeleteMap();
    applyMetadataAllowDeleteInElements(cloned.header, allowDeleteByKey);
    applyMetadataAllowDeleteInElements(cloned.main, allowDeleteByKey);
    applyMetadataAllowDeleteInElements(cloned.footer, allowDeleteByKey);
    const editableByKey = getEmrMetadataEditableMap();
    applyMetadataEditableInElements(cloned.header, editableByKey);
    applyMetadataEditableInElements(cloned.main, editableByKey);
    applyMetadataEditableInElements(cloned.footer, editableByKey);
  } else {
    clearMetadataRuntimeLocksInElements(cloned.header);
    clearMetadataRuntimeLocksInElements(cloned.main);
    clearMetadataRuntimeLocksInElements(cloned.footer);
  }
  enableTableBorderDrag(cloned.header);
  enableTableBorderDrag(cloned.main);
  enableTableBorderDrag(cloned.footer);
  return cloned;
}

/** 旧模板 tableToolDisabled 会把边框拖拽一并关掉，打开时去掉以便拖线框；页眉信头除外 */
function enableTableBorderDrag(elements: IEditorData['main'] | undefined) {
  if (!elements?.length) return;
  for (const el of elements) {
    if (el.id === EMR_LETTERHEAD_ID) {
      continue;
    }
    if (el.tableToolDisabled) {
      delete el.tableToolDisabled;
    }
    const rows = el.trList;
    if (!rows?.length) continue;
    for (const row of rows) {
      for (const cell of row.tdList ?? []) {
        enableTableBorderDrag(cell.value);
      }
    }
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** 判断是否为本工程 Canvas 信封 */
export function isCanvasPayload(value: unknown): value is CanvasEditorPayload {
  if (!isRecord(value)) return false;
  if (value.engine !== CANVAS_ENGINE) return false;
  return isRecord(value.data) && Array.isArray(value.data.main);
}

/** 接口 content（对象或 JSON 字符串）→ 可解析对象 */
export function parseTemplateContent(raw: unknown): unknown {
  if (raw === undefined || raw === null) return null;
  if (typeof raw === 'string') {
    const text = raw.trim();
    if (!text) return null;
    try {
      return JSON.parse(text) as unknown;
    } catch {
      return null;
    }
  }
  return raw;
}

/** 打开模板：Canvas 信封取出 data；无法识别则空白纸 */
export function toCanvasEditorData(raw: unknown): IEditorData {
  let parsed = parseTemplateContent(raw);
  // 兼容历史「JSON 字符串再包一层字符串」；只解一层不够会落到空白纸
  if (typeof parsed === 'string') {
    parsed = parseTemplateContent(parsed);
  }
  if (isCanvasPayload(parsed)) {
    return parsed.data;
  }
  if (isRecord(parsed) && Array.isArray(parsed.main)) {
    return {
      header: Array.isArray(parsed.header) ? (parsed.header as IEditorData['header']) : [],
      main: parsed.main as IEditorData['main'],
      footer: Array.isArray(parsed.footer) ? (parsed.footer as IEditorData['footer']) : [],
    };
  }
  return emptyCanvasData();
}

/** 把画布 data 打成存盘信封。模板页只依赖本函数，避免拉入院点文书预设包 */
export function wrapCanvasPayload(data: IEditorData): CanvasEditorPayload {
  return {
    engine: CANVAS_ENGINE,
    schema: 'v1',
    data,
  };
}

/** 编辑器值打成后端 content 字符串 */
export function serializeCanvasContent(data: IEditorData): string {
  return JSON.stringify(wrapCanvasPayload(data));
}
