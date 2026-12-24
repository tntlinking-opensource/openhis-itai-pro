/**
 * 填写槽五档边界（与 vite.canvas-editor-patch FILL 族字符串补丁同步）。
 *
 * |123| 人能停的档：
 *   槽外左  █|123|   打字→正文
 *   槽内起  |█123|   打字→元数据（PREFIX）
 *   槽内    |1█23|   打字→元数据
 *   槽内末  |123█|   打字→元数据（末字，竖线内侧）
 *   槽外右  |123|█   打字→正文（POSTFIX，竖线外侧）
 *
 * 纸面：只给 PREFIX/POSTFIX 各 4px 宽（打印仍 0）。禁止给 VALUE 加宽、禁止改
 * recordFillInfo、禁止 idle 竖线——那些会撑排版、竖线盖邻字。
 * 槽内起/槽内末光标再往里收 2px，避免骑在栅栏上。
 */

export const FILL_SLOT_BOUNDARY_GAP_PX = 4;
export const FILL_SLOT_CURSOR_GAP_PX = 2;
export const FILL_SLOT_CLICK_CORRIDOR_PX = 6;

export type FillSlotStop =
  | 'outsideLeft'
  | 'innerStart'
  | 'inner'
  | 'innerEnd'
  | 'outsideRight'
  | 'plain';

export interface FillSlotElement {
  controlId?: string;
  controlComponent?: string;
  control?: { type?: string; conceptId?: string };
  value?: string;
}

export interface FillSpan {
  id: string;
  start: number;
  end: number;
  prefixStart: number;
  firstContent: number;
  lastContent: number;
  postfixStart: number;
}

export interface FillSlotInfo {
  stop: FillSlotStop;
  /** 纸面口径 */
  label: string;
  /** 打字进哪 */
  typing: 'metadata' | 'body';
  controlId: string;
  index: number;
  component: string;
}

const STOP_LABEL: Record<FillSlotStop, string> = {
  outsideLeft: '槽外左',
  innerStart: '槽内起',
  inner: '槽内',
  innerEnd: '槽内末',
  outsideRight: '槽外右',
  plain: '正文',
};

/** 填写类控件（文本/数字/日期） */
export function isFillControlType(type: string | undefined): boolean {
  return type === 'text' || type === 'number' || type === 'date';
}

/** 槽头 */
export function isFillPrefixComp(comp: string | undefined): boolean {
  return comp === 'prefix' || comp === 'pre_text';
}

/** 槽尾 */
export function isFillPostfixComp(comp: string | undefined): boolean {
  return comp === 'postfix' || comp === 'post_text';
}

/** 可编辑内容（含空槽占位、含末字） */
export function isFillContentComp(comp: string | undefined): boolean {
  return comp === 'value' || comp === 'placeholder';
}

function isFillEl(el: FillSlotElement | undefined): boolean {
  return !!el?.controlId && isFillControlType(el.control?.type);
}

/** 从任意一颗控件字找回整段槽 */
export function findFillSpan(
  list: FillSlotElement[],
  index: number,
): FillSpan | null {
  if (index < 0 || index >= list.length) return null;
  const el = list[index];
  if (!isFillEl(el) || !el?.controlId) return null;
  const id = el.controlId;
  let start = index;
  let end = index;
  while (start > 0 && list[start - 1]?.controlId === id) start -= 1;
  while (end < list.length - 1 && list[end + 1]?.controlId === id) end += 1;
  let prefixStart = -1;
  let firstContent = -1;
  let lastContent = -1;
  let postfixStart = -1;
  for (let i = start; i <= end; i += 1) {
    const comp = list[i]?.controlComponent;
    if (isFillPrefixComp(comp)) {
      if (prefixStart < 0) prefixStart = i;
    } else if (isFillContentComp(comp)) {
      if (firstContent < 0) firstContent = i;
      lastContent = i;
    } else if (isFillPostfixComp(comp)) {
      if (postfixStart < 0) postfixStart = i;
    }
  }
  return { id, start, end, prefixStart, firstContent, lastContent, postfixStart };
}

/** 折叠光标落在哪一档；index = 光标前一颗字（库 range.startIndex） */
export function classifyFillSlot(
  list: FillSlotElement[],
  index: number,
): FillSlotInfo {
  const el = list[index];
  const next = list[index + 1];
  if (isFillEl(el)) {
    const span = findFillSpan(list, index);
    const comp = el?.controlComponent || '';
    if (isFillPrefixComp(comp)) {
      return pack(list, index, 'innerStart', 'metadata', el?.controlId || '', comp);
    }
    if (isFillPostfixComp(comp)) {
      return pack(list, index, 'outsideRight', 'body', el?.controlId || '', comp);
    }
    if (isFillContentComp(comp) && span) {
      const empty = span.firstContent === span.lastContent;
      if (index === span.lastContent) {
        return pack(
          list,
          index,
          'innerEnd',
          'metadata',
          el?.controlId || '',
          comp,
          empty && comp === 'placeholder' ? '槽内（空）' : undefined,
        );
      }
      return pack(list, index, 'inner', 'metadata', el?.controlId || '', comp);
    }
    return pack(list, index, 'plain', 'body', el?.controlId || '', comp);
  }
  if (
    next &&
    isFillEl(next) &&
    isFillPrefixComp(next.controlComponent) &&
    el?.controlId !== next.controlId
  ) {
    return {
      stop: 'outsideLeft',
      label: STOP_LABEL.outsideLeft,
      typing: 'body',
      controlId: next.controlId || '',
      index,
      component: el?.controlComponent || '',
    };
  }
  return {
    stop: 'plain',
    label: STOP_LABEL.plain,
    typing: 'body',
    controlId: '',
    index,
    component: el?.controlComponent || '',
  };
}

function pack(
  list: FillSlotElement[],
  index: number,
  stop: FillSlotStop,
  typing: 'metadata' | 'body',
  controlId: string,
  component: string,
  label?: string,
): FillSlotInfo {
  void list;
  return {
    stop,
    label: label || STOP_LABEL[stop],
    typing,
    controlId,
    index,
    component,
  };
}

/** 连续前后缀收成一档；禁止连跳 VALUE/PLACEHOLDER，禁止把末字当成已出槽 */
export function skipFillBoundary(
  list: FillSlotElement[],
  index: number,
  dir: number,
): number {
  if (index < 0 || index >= list.length) return index;
  const el = list[index];
  if (!isFillEl(el) || !el?.controlId) return index;
  const id = el.controlId;
  const comp = el.controlComponent;
  if (isFillPrefixComp(comp)) return coalesceBoundary(list, index, dir, id, 'prefix');
  if (isFillPostfixComp(comp)) return coalesceBoundary(list, index, dir, id, 'postfix');
  return index;
}

function coalesceBoundary(
  list: FillSlotElement[],
  from: number,
  dir: number,
  id: string,
  kind: 'prefix' | 'postfix',
): number {
  let i = from;
  const step = dir > 0 ? 1 : -1;
  const match = kind === 'prefix' ? isFillPrefixComp : isFillPostfixComp;
  while (true) {
    const next = i + step;
    if (next < 0 || next >= list.length) break;
    const el = list[next];
    if (el?.controlId !== id || !match(el.controlComponent)) break;
    i = next;
  }
  return i;
}

/** 模拟库先 ±1 再 skip：一次方向键只走一档 */
export function stepFillArrow(
  list: FillSlotElement[],
  index: number,
  dir: number,
): number {
  const next = index + dir;
  if (next < 0 || next >= list.length) return index;
  return skipFillBoundary(list, next, dir);
}

/** 折叠光标在 VALUE/PLACEHOLDER 才算 editing（含槽内末；PREFIX/POSTFIX 不算） */
export function isFillEditingIndex(list: FillSlotElement[], index: number): boolean {
  const el = list[index];
  return isFillEl(el) && isFillContentComp(el?.controlComponent);
}

/** 画光标用的水平偏移：只动 DOM。格子含 4px 前后缀，竖线在垫的外沿，内外再各收 2px */
export function fillSlotCursorOffsetPx(
  list: FillSlotElement[],
  index: number,
): number {
  const stop = classifyFillSlot(list, index).stop;
  if (stop === 'outsideLeft' || stop === 'innerEnd') return -FILL_SLOT_CURSOR_GAP_PX;
  if (stop === 'innerStart' || stop === 'outsideRight') return FILL_SLOT_CURSOR_GAP_PX;
  return 0;
}

/**
 * 点在内容盒内保持库命中；点左栅栏左侧的前缀垫 → 槽内起；点右栅栏右侧的后缀垫 → 槽外右。
 * 点在右栅栏像素上仍算槽内末（继续写元数据），必须越过栅栏才出槽。
 */
export function snapFillClickIndex(
  list: FillSlotElement[],
  index: number,
  clickX: number,
  leftFence: number | null,
  rightFence: number | null,
): number {
  let span = findFillSpan(list, index);
  if (!span && index + 1 < list.length) span = findFillSpan(list, index + 1);
  if (!span && index - 1 >= 0) span = findFillSpan(list, index - 1);
  if (!span) return index;
  const el = list[index];
  const near =
    el?.controlId === span.id ||
    index === span.start - 1 ||
    index === span.end ||
    index === span.end + 1;
  if (!near) return index;
  const innerStart = span.prefixStart >= 0 ? span.prefixStart : span.firstContent;
  const innerEnd = span.lastContent >= 0 ? span.lastContent : span.postfixStart;
  const outerRight = span.postfixStart >= 0 ? span.postfixStart : span.end;
  const outerLeft = Math.max(0, innerStart >= 0 ? innerStart - 1 : span.start - 1);

  if (leftFence != null && clickX < leftFence) {
    if (clickX >= leftFence - FILL_SLOT_BOUNDARY_GAP_PX) return innerStart;
    if (leftFence - clickX <= FILL_SLOT_CLICK_CORRIDOR_PX) return outerLeft;
    return index;
  }
  if (rightFence != null && clickX > rightFence) {
    if (clickX <= rightFence + FILL_SLOT_BOUNDARY_GAP_PX) return outerRight;
    if (clickX - rightFence <= FILL_SLOT_CLICK_CORRIDOR_PX) return outerRight;
    return index;
  }
  if (
    leftFence != null &&
    rightFence != null &&
    clickX >= leftFence &&
    clickX <= rightFence
  ) {
    if (isFillPrefixComp(el?.controlComponent) && span.firstContent >= 0) {
      return span.firstContent;
    }
    if (isFillPostfixComp(el?.controlComponent) && innerEnd >= 0) {
      return innerEnd;
    }
  }
  return index;
}
