import {
  EditorZone,
  ElementType,
  VerticalAlign,
  type Command,
  type IElement,
} from '@hufe921/canvas-editor';

/** 横线命中放宽：库把分割线行高做成线宽（约 1px），不放宽根本点不中 */
export const SEPARATOR_HIT_SLOP = 8;
/** 工具条上移/下移一步的间距 */
export const SEPARATOR_GAP_STEP = 4;
/** 横线与上方内容的间距上限，避免页眉被撑破 */
export const SEPARATOR_GAP_MAX = 120;

export interface EditorZoneData {
  header?: IElement[];
  main: IElement[];
  footer?: IElement[];
}

export interface ZoneElementPack {
  zone: EditorZone;
  list: IElement[];
  data: EditorZoneData;
}

/** 把间距钳在 0～上限 */
export function clampSeparatorGap(value: number): number {
  if (!Number.isFinite(value)) return 0;
  if (value < 0) return 0;
  if (value > SEPARATOR_GAP_MAX) return SEPARATOR_GAP_MAX;
  return Math.round(value);
}

/** 当前编辑区（页眉 / 正文 / 页脚）的元素列表 */
export function zoneElements(
  data: EditorZoneData,
  zone?: EditorZone,
): IElement[] | undefined {
  if (zone === EditorZone.HEADER) return data.header;
  if (zone === EditorZone.FOOTER) return data.footer;
  if (zone === EditorZone.MAIN) return data.main;
  return undefined;
}

/** 按当前光标区取出可改的元素包 */
export function activeZoneList(cmd: Command): ZoneElementPack | null {
  const data = cmd.getValue()?.data as EditorZoneData | undefined;
  if (!data?.main) return null;
  const zone = cmd.getRangeContext()?.zone ?? cmd.getRange()?.zone ?? EditorZone.MAIN;
  const list = zoneElements(data, zone);
  if (!list) return null;
  return { zone, list, data };
}

/** 把某一区的新列表写回三区结构 */
export function zoneWritePayload(
  data: EditorZoneData,
  zone: EditorZone,
  list: IElement[],
): EditorZoneData {
  if (zone === EditorZone.HEADER) {
    return { header: list, main: data.main, footer: data.footer ?? [] };
  }
  if (zone === EditorZone.FOOTER) {
    return { header: data.header ?? [], main: data.main, footer: list };
  }
  return { header: data.header ?? [], main: list, footer: data.footer ?? [] };
}

/** 空白换行（含库内部零宽段首） */
export function isBlankBreak(el: IElement | undefined): boolean {
  if (!el) return false;
  if (el.type && el.type !== ElementType.TEXT) return false;
  const value = el.value ?? '';
  return value === '\n' || value === '\u200b' || value === '';
}

/** 光标处或紧邻的分割线下标 */
export function findSeparatorIndex(
  cmd: Command,
  pack?: ZoneElementPack | null,
): number {
  const ctx = cmd.getRangeContext();
  const range = cmd.getRange();
  const zonePack = pack ?? activeZoneList(cmd);
  if (!zonePack || range.endIndex < 0) return -1;
  const { list } = zonePack;
  const end = range.endIndex;
  if (list[end]?.type === ElementType.SEPARATOR) return end;
  if (list[end + 1]?.type === ElementType.SEPARATOR) return end + 1;
  if (ctx?.endElement?.type === ElementType.SEPARATOR) {
    return list.findIndex(
      (el) => el === ctx.endElement || (el.id && el.id === ctx.endElement.id),
    );
  }
  if (ctx?.startElement?.type === ElementType.SEPARATOR) {
    return list.findIndex(
      (el) => el === ctx.startElement || (el.id && el.id === ctx.startElement.id),
    );
  }
  return -1;
}

/** 页眉/页脚：光标不在线上时仍认该区最后一条横线；正文必须点在线上 */
export function findSeparatorIndexFallback(
  cmd: Command,
  pack: ZoneElementPack,
): number {
  const hit = findSeparatorIndex(cmd, pack);
  if (hit >= 0) return hit;
  if (pack.zone !== EditorZone.HEADER && pack.zone !== EditorZone.FOOTER) return -1;
  for (let i = pack.list.length - 1; i >= 0; i--) {
    if (pack.list[i]?.type === ElementType.SEPARATOR) return i;
  }
  return -1;
}

/** 给横线补 id，后续才能按 id 改间距/线型 */
export function ensureSeparatorId(el: IElement, index: number): IElement {
  if (el.id) return el;
  return { ...el, id: `emr-sep-${index}` };
}

/** 写横线与上方内容的间距（库 spacingBefore；横线行靠 SEP 补丁认） */
export function withSeparatorGap(list: IElement[], index: number, gap: number): IElement[] {
  const el = list[index];
  if (!el || el.type !== ElementType.SEPARATOR) return list;
  const next = [...list];
  next[index] = {
    ...ensureSeparatorId(el, index),
    spacingBefore: clampSeparatorGap(gap),
  };
  return next;
}

function cloneElement(el: IElement): IElement {
  return JSON.parse(JSON.stringify(el)) as IElement;
}

/**
 * 去掉横线正上方的空行，并把紧挨着的表格段后距收掉。
 * 页眉「无框表 + 底线」时，表自带的行距和表后换行会把字顶离横线。
 */
export function tightenSeparatorAbove(
  list: IElement[],
  index: number,
): { list: IElement[]; index: number } | null {
  const el = list[index];
  if (!el || el.type !== ElementType.SEPARATOR) return null;
  const next = list.map((item) => item);
  let cursor = index;
  while (cursor > 0 && isBlankBreak(next[cursor - 1])) {
    next.splice(cursor - 1, 1);
    cursor -= 1;
  }
  const prev = next[cursor - 1];
  if (prev?.type === ElementType.TABLE) {
    const table = cloneElement(prev);
    table.rowMargin = 0;
    table.spacingAfter = 0;
    const rows = table.trList ?? [];
    if (rows.length === 1) {
      for (const cell of rows[0]?.tdList ?? []) {
        cell.verticalAlign = VerticalAlign.BOTTOM;
      }
    }
    next[cursor - 1] = table;
  }
  next[cursor] = {
    ...ensureSeparatorId(next[cursor], cursor),
    spacingBefore: 0,
  };
  return { list: next, index: cursor };
}

/**
 * 上移/下移：先改 spacingBefore；贴死后上移则收掉空行和表下段距。
 * dir=1 下移，dir=-1 上移。
 */
export function nudgeSeparatorList(
  list: IElement[],
  index: number,
  dir: 1 | -1,
): { list: IElement[]; index: number } | null {
  const el = list[index];
  if (!el || el.type !== ElementType.SEPARATOR) return null;
  const gap = el.spacingBefore ?? 0;
  if (dir === 1) {
    return { list: withSeparatorGap(list, index, gap + SEPARATOR_GAP_STEP), index };
  }
  if (gap >= SEPARATOR_GAP_STEP) {
    return { list: withSeparatorGap(list, index, gap - SEPARATOR_GAP_STEP), index };
  }
  return tightenSeparatorAbove(list, index);
}
