import {
  EditorZone,
  ElementType,
  type Command,
  type IElement,
  type IElementPosition,
} from '@hufe921/canvas-editor';

import {
  SEPARATOR_HIT_SLOP,
  clampSeparatorGap,
  tightenSeparatorAbove,
  zoneWritePayload,
  type EditorZoneData,
} from './separator-layout';

interface PagePoint {
  x: number;
  y: number;
  pageNo: number;
  page: HTMLElement;
}

interface ZoneFrame {
  getElementList?: () => IElement[];
  getPositionList?: () => IElementPosition[];
}

interface SeparatorDraw {
  isReadonly?: () => boolean;
  render?: (option: Record<string, boolean>) => void;
  getPageContainer?: () => HTMLElement;
  getOptions?: () => { scale?: number };
  getHeader?: () => ZoneFrame;
  getFooter?: () => ZoneFrame;
  getOriginalMainElementList?: () => IElement[];
  getPosition?: () => {
    getOriginalMainPositionList?: () => IElementPosition[];
  };
  getZone?: () => {
    getZone?: () => EditorZone;
    getZoneByY?: (y: number, pageNo?: number) => EditorZone;
  };
}

export interface SeparatorHit {
  zone: EditorZone;
  index: number;
  element: IElement;
}

interface SeparatorDragSession {
  zone: EditorZone;
  index: number;
  startClientY: number;
  lastClientY: number;
  startGap: number;
  lastGap: number;
}

export interface BindSeparatorDragOptions {
  getDraw: () => SeparatorDraw | null;
  getCommand: () => Command | null;
  isReadonly: () => boolean;
  onEdit: () => void;
}

let dragging = false;

/** 横线是否正在被拖 */
export function isSeparatorDragging(): boolean {
  return dragging;
}

/** 把鼠标事件换成当前页画布坐标（对齐库 si） */
function pageFromEvent(evt: MouseEvent, pageContainer: HTMLElement): PagePoint | null {
  let node: Element | null = evt.target instanceof Element ? evt.target : null;
  while (node && node.parentElement !== pageContainer) {
    if (node === pageContainer) return null;
    node = node.parentElement;
  }
  if (!node?.hasAttribute('data-index')) return null;
  const pageNo = Number(node.getAttribute('data-index'));
  if (!Number.isInteger(pageNo)) return null;
  if (!(node instanceof HTMLElement) && !(node instanceof SVGSVGElement)) return null;
  const rect = node.getBoundingClientRect();
  const clientWidth = node instanceof HTMLElement ? node.clientWidth : 0;
  const clientHeight = node instanceof HTMLElement ? node.clientHeight : 0;
  const width = clientWidth || rect.width;
  const height = clientHeight || rect.height;
  const sx = rect.width ? width / rect.width : 1;
  const sy = rect.height ? height / rect.height : 1;
  return {
    x: (evt.clientX - rect.left) * sx,
    y: (evt.clientY - rect.top) * sy,
    pageNo,
    page: node as HTMLElement,
  };
}

/** 点是否落在横线放宽后的命中带里 */
function isNearSeparator(pos: IElementPosition, x: number, y: number, slop: number): boolean {
  const top = pos.coordinate?.leftTop?.[1];
  const left = pos.coordinate?.leftTop?.[0];
  const right = pos.coordinate?.rightTop?.[0];
  if (top == null || left == null || right == null) return false;
  return Math.abs(y - top) <= slop && x >= left - 4 && x <= right + 4;
}

/** 在某一区的位置表里找最近的横线 */
function hitInZone(
  zone: EditorZone,
  list: IElement[] | undefined,
  positions: IElementPosition[] | undefined,
  x: number,
  y: number,
): SeparatorHit | null {
  if (!list?.length || !positions?.length) return null;
  const limit = Math.min(list.length, positions.length);
  for (let i = 0; i < limit; i++) {
    const el = list[i];
    if (el?.type !== ElementType.SEPARATOR) continue;
    if (!isNearSeparator(positions[i], x, y, SEPARATOR_HIT_SLOP)) continue;
    return { zone, index: i, element: el };
  }
  return null;
}

/** 命中纸面上的横线（含未进入页眉编辑时的页眉线） */
export function hitSeparator(draw: SeparatorDraw | null, evt: MouseEvent): SeparatorHit | null {
  const pageContainer = draw?.getPageContainer?.();
  if (!draw || !pageContainer) return null;
  const page = pageFromEvent(evt, pageContainer);
  if (!page) return null;
  const guessed = draw.getZone?.().getZoneByY?.(page.y, page.pageNo) ?? EditorZone.MAIN;
  const header = draw.getHeader?.();
  const footer = draw.getFooter?.();
  const packs: Array<{ zone: EditorZone; list?: IElement[]; pos?: IElementPosition[] }> = [
    {
      zone: EditorZone.HEADER,
      list: header?.getElementList?.(),
      pos: header?.getPositionList?.(),
    },
    {
      zone: EditorZone.MAIN,
      list: draw.getOriginalMainElementList?.(),
      pos: draw.getPosition?.().getOriginalMainPositionList?.(),
    },
    {
      zone: EditorZone.FOOTER,
      list: footer?.getElementList?.(),
      pos: footer?.getPositionList?.(),
    },
  ];
  const ordered = [
    ...packs.filter((item) => item.zone === guessed),
    ...packs.filter((item) => item.zone !== guessed),
  ];
  for (const pack of ordered) {
    const hit = hitInZone(pack.zone, pack.list, pack.pos, page.x, page.y);
    if (hit) return hit;
  }
  return null;
}

/** 拖动中只改内存并重绘，不进撤销栈 */
function paintSeparatorGap(draw: SeparatorDraw, zone: EditorZone, index: number, gap: number) {
  const list =
    zone === EditorZone.HEADER
      ? draw.getHeader?.()?.getElementList?.()
      : zone === EditorZone.FOOTER
        ? draw.getFooter?.()?.getElementList?.()
        : draw.getOriginalMainElementList?.();
  const el = list?.[index];
  if (!el || el.type !== ElementType.SEPARATOR) return;
  el.spacingBefore = clampSeparatorGap(gap);
  if (!el.id) el.id = `emr-sep-${index}`;
  draw.render?.({
    isSubmitHistory: false,
    isSetCursor: false,
  });
}

/** 松开时整区写回，只产生一条撤销记录 */
function commitSeparatorGap(cmd: Command, zone: EditorZone, index: number, gap: number) {
  const data = cmd.getValue()?.data as EditorZoneData | undefined;
  if (!data?.main) return;
  const list =
    zone === EditorZone.HEADER
      ? [...(data.header ?? [])]
      : zone === EditorZone.FOOTER
        ? [...(data.footer ?? [])]
        : [...data.main];
  const el = list[index];
  if (!el || el.type !== ElementType.SEPARATOR) return;
  if (gap <= 0) {
    const tight = tightenSeparatorAbove(list, index);
    if (tight) {
      cmd.executeSetValue(zoneWritePayload(data, zone, tight.list), { isSetCursor: false });
      cmd.executeSetRange(tight.index, tight.index);
      return;
    }
  }
  list[index] = {
    ...el,
    id: el.id || `emr-sep-${index}`,
    spacingBefore: clampSeparatorGap(gap),
  };
  cmd.executeSetValue(zoneWritePayload(data, zone, list), { isSetCursor: false });
  cmd.executeSetRange(index, index);
}

/** 把画布光标改成可拖横线的上下箭头 */
function setPageCursor(target: EventTarget | null, cursor: string) {
  const el = target instanceof HTMLElement ? target : null;
  if (!el) return;
  if (el.style.cursor === 'copy' || el.style.cursor === 'col-resize') return;
  if (el.style.cursor !== cursor) el.style.cursor = cursor;
}

/**
 * 纸面横线拖动：悬停出上下箭头，按住可改与上方内容的间距。
 * 点到页眉/页脚线时会先切区，不必先点「编辑页眉」。
 */
export function bindSeparatorDrag(options: BindSeparatorDragOptions): () => void {
  const pageContainer = options.getDraw()?.getPageContainer?.();
  if (!pageContainer) return () => {};

  let session: SeparatorDragSession | null = null;
  let moveRaf = 0;

  /** 拖动中按鼠标位移改间距 */
  function onWindowMove(evt: MouseEvent) {
    if (!session) return;
    const cmd = options.getCommand();
    const draw = options.getDraw();
    if (!cmd || !draw) return;
    const scale = draw.getOptions?.().scale || 1;
    session.lastClientY = evt.clientY;
    const nextGap = clampSeparatorGap(
      session.startGap + (evt.clientY - session.startClientY) / scale,
    );
    if (nextGap === session.lastGap) return;
    session.lastGap = nextGap;
    if (moveRaf) cancelAnimationFrame(moveRaf);
    const snap = session;
    moveRaf = requestAnimationFrame(() => {
      moveRaf = 0;
      if (!session || session !== snap) return;
      paintSeparatorGap(draw, snap.zone, snap.index, nextGap);
    });
  }

  /** 松开结束拖动 */
  function onWindowUp() {
    if (!session) return;
    if (moveRaf) {
      cancelAnimationFrame(moveRaf);
      moveRaf = 0;
    }
    const cmd = options.getCommand();
    const movedUp = session.startClientY - session.lastClientY > 2;
    if (cmd && (session.lastGap !== session.startGap || (session.lastGap === 0 && movedUp))) {
      commitSeparatorGap(cmd, session.zone, session.index, session.lastGap);
      options.onEdit();
    }
    session = null;
    dragging = false;
    window.removeEventListener('mousemove', onWindowMove, true);
    window.removeEventListener('mouseup', onWindowUp, true);
  }

  /** 按住横线开始拖 */
  function onPointerDown(evt: MouseEvent) {
    if (evt.button !== 0) return;
    if (options.isReadonly()) return;
    const draw = options.getDraw();
    const cmd = options.getCommand();
    if (!draw || !cmd || draw.isReadonly?.()) return;
    const hit = hitSeparator(draw, evt);
    if (!hit) return;
    evt.preventDefault();
    evt.stopPropagation();
    const currentZone = draw.getZone?.().getZone?.();
    if (hit.zone !== currentZone) {
      cmd.executeSetZone(hit.zone);
    }
    cmd.executeSetRange(hit.index, hit.index);
    session = {
      zone: hit.zone,
      index: hit.index,
      startClientY: evt.clientY,
      lastClientY: evt.clientY,
      startGap: hit.element.spacingBefore ?? 0,
      lastGap: hit.element.spacingBefore ?? 0,
    };
    dragging = true;
    setPageCursor(evt.target, 'row-resize');
    window.addEventListener('mousemove', onWindowMove, true);
    window.addEventListener('mouseup', onWindowUp, true);
  }

  /** 悬停横线时换成上下箭头 */
  function onPointerMove(evt: MouseEvent) {
    if (session) return;
    if (options.isReadonly()) return;
    const hit = hitSeparator(options.getDraw(), evt);
    setPageCursor(evt.target, hit ? 'row-resize' : 'text');
  }

  pageContainer.addEventListener('mousedown', onPointerDown, true);
  pageContainer.addEventListener('mousemove', onPointerMove, true);
  return () => {
    onWindowUp();
    pageContainer.removeEventListener('mousedown', onPointerDown, true);
    pageContainer.removeEventListener('mousemove', onPointerMove, true);
  };
}
