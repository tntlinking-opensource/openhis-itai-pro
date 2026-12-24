import type { Command, IElement, IRange } from '@hufe921/canvas-editor';

/** 粘贴/导入时跟光标走的字符样式；不写死宋体 16 */
export interface CanvasPasteCharStyle {
  font?: string;
  size?: number;
  bold?: boolean;
  italic?: boolean;
  underline?: boolean;
  strikeout?: boolean;
  color?: string;
}

/** 把目标格式铺到一个文字元素上（换行同样带上，避免下一段掉回默认字号） */
function withDestStyle(value: string, style?: CanvasPasteCharStyle | null): IElement {
  const el: IElement = { value };
  if (!style) return el;
  if (style.font) el.font = style.font;
  if (style.size) el.size = style.size;
  if (style.bold) el.bold = true;
  if (style.italic) el.italic = true;
  if (style.underline) el.underline = true;
  if (style.strikeout) el.strikeout = true;
  if (style.color) el.color = style.color;
  return el;
}

/** 纯文本 → canvas 元素列表（换行拆成独立 `\n` 元素；样式跟光标，不写死宋体 16） */
export function plainTextToCanvasElements(
  text: string,
  style?: CanvasPasteCharStyle | null,
): IElement[] {
  const parts = text.split('\n');
  const elements: IElement[] = [];
  for (let i = 0; i < parts.length; i += 1) {
    const line = parts[i] ?? '';
    if (line) {
      elements.push(withDestStyle(line, style));
    }
    if (i < parts.length - 1) {
      elements.push(withDestStyle('\n', style));
    }
  }
  return elements;
}

/** 选区是否可用（抢焦后常见 start/end=-1） */
export function isValidCanvasRange(range: IRange | null | undefined): range is IRange {
  return !!range && range.startIndex !== -1 && range.endIndex !== -1;
}

/** 快照当前选区，供弹窗抢焦后还原插入落点；无效选区返回 null */
export function captureCanvasInsertRange(command: Command | null | undefined): IRange | null {
  if (!command) return null;
  const range = command.getRange();
  if (range == null) return null;
  const snap: IRange = {
    startIndex: range.startIndex,
    endIndex: range.endIndex,
    isCrossRowCol: range.isCrossRowCol,
    tableId: range.tableId,
    startTdIndex: range.startTdIndex,
    endTdIndex: range.endTdIndex,
    startTrIndex: range.startTrIndex,
    endTrIndex: range.endTrIndex,
    zone: range.zone,
  };
  return isValidCanvasRange(snap) ? snap : null;
}

/**
 * 在光标/选区处插入诊断、医嘱纯文本。
 * 落在 TEXT 控件内时由 canvas-editor 写入控件值。
 *
 * 注意：executeFocus() 无参会把光标挪到正文末尾（库默认 position=AFTER），
 * 弹窗/右键抢焦后必须带 range 回焦，否则会贴到整页最下方。
 */
export function insertCanvasImportText(options: {
  command: Command | null | undefined;
  text: string;
  range?: IRange | null;
  /** 匹配当前格式：跟光标的字号/字体；不传则只插字，不写死宋体 16 */
  style?: CanvasPasteCharStyle | null;
}): boolean {
  const { command, text } = options;
  if (!command || !text) return false;
  const elements = plainTextToCanvasElements(text, options.style);
  if (elements.length === 0) return false;

  // 弹窗抢焦后直播选区常为 -1，必须用冻结落点回焦再插
  const range = isValidCanvasRange(options.range)
    ? options.range
    : captureCanvasInsertRange(command);
  if (!isValidCanvasRange(range)) return false;

  if (range.zone != null) {
    command.executeSetZone(range.zone);
  }
  command.executeFocus({ range });
  command.executeInsertElementList(elements, { isReplace: true });
  return true;
}
