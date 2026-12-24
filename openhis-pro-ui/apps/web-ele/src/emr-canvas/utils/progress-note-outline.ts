import type { Command, IElement } from '@hufe921/canvas-editor';
import { EditorZone, ElementType, RowFlex, TitleLevel } from '@hufe921/canvas-editor';

import dayjs from 'dayjs';

import { EMR_PROGRESS_ENTRY_TITLE_CONCEPT_ID } from '#/views/basic/emr-template/emr-progress-note.constants';

/** 病程文书下的一段目录项（对应纸面一个标题行） */
export interface ProgressNoteOutlineEntry {
  titleId: string;
  label: string;
  /** 标题行在 main 中的元素下标，启发式定位用 */
  cursorIndex?: number;
}

export type ProgressNoteOutlineMap = Record<string, ProgressNoteOutlineEntry[]>;

/** 纸面一行：TITLE 整块一行，其余按换行切 */
interface PaperLine {
  startIndex: number;
  endIndex: number;
  elements: IElement[];
  text: string;
  compact: string;
  isTitle: boolean;
  titleId: string;
  conceptId: string;
}

/** 扫描结果，盖章时回写 titleId */
interface CollectedEntry {
  titleId: string;
  label: string;
  cursorIndex: number;
  lineIndex: number;
  needsStamp: boolean;
}

/** 插入弹窗常用名 + 现场常见段名，去空格后全等即认标题 */
const PROGRESS_TITLE_WHITELIST = new Set([
  '日常病程记录',
  '主治查房记录',
  '主治医师查房记录',
  '主治医生查房记录',
  '上级医师查房记录',
  '科主任查房记录',
  '首次病程记录',
  '术后病程记录',
  '抢救记录',
  '会诊记录',
  '交班记录',
  '接班记录',
  '交接班记录',
  '阶段小结',
  '转入记录',
  '转出记录',
  '疑难病例讨论',
  '术前讨论',
  '死亡讨论',
]);

/** 模板封面，下一行不是「时间：」时不当段 */
const PROGRESS_COVER_HEADINGS = new Set(['病程记录', '首次病程', '首次病程记录']);

const PROGRESS_TIME_LINE_RE =
  /^时间[：:]\s*(\d{4}[-/.年]\d{1,2}[-/.月]\d{1,2}(?:[日T\s]+\d{1,2}:\d{2}(?::\d{2})?)?)/;

/** 侧栏用紧凑段名，去掉纸面标题里的字间空格 */
function compactProgressTitle(kindName: string): string {
  return kindName.replace(/\s+/g, '').trim() || '日常病程记录';
}

/** 行文案去空格；空行保持空，不当成「日常病程记录」 */
function compactLineText(text: string): string {
  return text.replace(/\u200B/g, '').replace(/\s+/g, '').trim();
}

/** 纸面标题：每个字中间加空格，如 科 主 任 查 房 记 录 */
function spaceProgressPaperTitle(kindName: string): string {
  return Array.from(compactProgressTitle(kindName)).join(' ');
}

/** 侧栏叶子：月日 + 段名，如 1202科主任查房记录。纸面标题不再带月日 */
export function formatProgressEntryLabel(kindName: string, at = new Date()): string {
  const name = compactProgressTitle(kindName);
  if (/^\d{4}/.test(name)) return name;
  const when = Number.isNaN(at.getTime()) ? new Date() : at;
  return `${dayjs(when).format('MMDD')}${name}`;
}

/** 纸面时间行：时间：2026-12-02 08:25 */
export function formatProgressEntryTimeLine(at = new Date()): string {
  const when = Number.isNaN(at.getTime()) ? new Date() : at;
  return `时间：${dayjs(when).format('YYYY-MM-DD HH:mm')}`;
}

/** getValue 默认会丢掉 titleId / title，目录定位必须显式拣出来 */
const PROGRESS_TITLE_PICK_ATTRS: Array<keyof IElement> = ['titleId', 'id', 'title'];

function nextProgressTitleId(): string {
  return `pn-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`;
}

/** 手写/粘贴段用确定性 id，同一纸面多次扫描、历史树点开能对上 */
function heuristicTitleId(compact: string, timeKey: string, occurrence: number): string {
  const raw = `${compact}|${timeKey}|${occurrence}`;
  let hash = 2166136261;
  for (let i = 0; i < raw.length; i += 1) {
    hash ^= raw.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return `pn-h-${(hash >>> 0).toString(36)}`;
}

/** 元素是否为带 pn-entry 记号的病程标题 */
function isProgressEntryTitle(el: IElement | undefined): boolean {
  if (!el) return false;
  const concept = String(el.title?.conceptId ?? '').trim();
  return concept === EMR_PROGRESS_ENTRY_TITLE_CONCEPT_ID;
}

function isCanvasTitle(el: IElement | undefined): boolean {
  return Boolean(el && el.type === ElementType.TITLE);
}

function isLineBreak(el: IElement | undefined): boolean {
  if (!el) return false;
  return el.value === '\n' || el.value === '\r\n' || el.value === '\u200B';
}

/** 画布内部换行常是零宽空格，getValue 才会改成 \n */
function isBreakChar(ch: string): boolean {
  return ch === '\n' || ch === '\r' || ch === '\u200B';
}

interface PaperToken {
  ch: string;
  index: number;
  isTitle: boolean;
  titleId: string;
  conceptId: string;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** 从信封或裸 data 取出 main，不经过 station-bridge，避免目录扫描拉进 UI 包 */
function toEditorData(content: unknown): {
  header?: IElement[];
  main?: IElement[];
  footer?: IElement[];
} {
  let parsed: unknown = content;
  // 接口有时套两层 JSON 字符串
  for (let i = 0; i < 2; i += 1) {
    if (typeof parsed !== 'string') break;
    try {
      parsed = JSON.parse(parsed) as unknown;
    } catch {
      return { header: [], main: [], footer: [] };
    }
  }
  if (
    isRecord(parsed) &&
    parsed.engine === 'canvas-editor' &&
    isRecord(parsed.data) &&
    Array.isArray(parsed.data.main)
  ) {
    return parsed.data as {
      header?: IElement[];
      main?: IElement[];
      footer?: IElement[];
    };
  }
  if (isRecord(parsed) && Array.isArray(parsed.main)) {
    return parsed as { header?: IElement[]; main?: IElement[]; footer?: IElement[] };
  }
  return { header: [], main: [], footer: [] };
}

function wrapEditorDoc(data: {
  header?: IElement[];
  main?: IElement[];
  footer?: IElement[];
}) {
  return {
    engine: 'canvas-editor',
    schema: 'v1',
    data,
  };
}

/** 拼标题可见文字（TITLE 包一层 valueList，或逐字 titleId） */
function collectTitleText(el: IElement): string {
  const parts: string[] = [];
  const push = (raw: string | undefined) => {
    const v = raw ?? '';
    if (!v || v === '\n' || v === '\r\n') return;
    parts.push(v);
  };
  push(el.value);
  const nested = el.valueList ?? [];
  for (const child of nested) {
    push(child.value);
  }
  return parts.join('');
}

/** 模板纸面标题「病程记录」，不能当一段病程再贴进去 */
function isProgressPaperHeading(el: IElement | undefined): boolean {
  if (!el) return false;
  const compact = compactLineText(collectTitleText(el));
  return PROGRESS_COVER_HEADINGS.has(compact);
}

/** 从一行原文里解析「时间：」 */
function parseProgressTimeLine(text: string): Date | undefined {
  const trimmed = text.replace(/\u200B/g, '').trim();
  const matched = PROGRESS_TIME_LINE_RE.exec(trimmed);
  const raw = matched?.[1];
  if (!raw) return undefined;
  const normalized = raw
    .replace(/年|月/g, '-')
    .replace(/日/g, ' ')
    .replace(/\./g, '-')
    .replace(/T/g, ' ')
    .trim();
  const parsed = new Date(normalized.replace(/-/g, '/'));
  return Number.isNaN(parsed.getTime()) ? undefined : parsed;
}

function isProgressTimeLineText(text: string): boolean {
  return Boolean(parseProgressTimeLine(text));
}

/** 「时间：」后接日期槽、尚未写出数字时也当时间行 */
function isProgressTimeAnchorLine(text: string): boolean {
  if (isProgressTimeLineText(text)) return true;
  const compact = compactLineText(text);
  return compact === '时间' || compact.startsWith('时间：') || compact.startsWith('时间:');
}

/** 白名单或「关键词 + 记录/讨论/小结」，排除正文句子 */
function looksLikeProgressTitle(compact: string): boolean {
  if (!compact || compact.length < 2 || compact.length > 20) return false;
  if (/[。；;]/.test(compact)) return false;
  if (PROGRESS_TITLE_WHITELIST.has(compact)) return true;
  const hasKeyword =
    /病程|查房|会诊|抢救|讨论|谈话|交班|接班|转入|转出|阶段小结/.test(compact);
  const hasSuffix = /(记录|讨论|小结)$/.test(compact);
  return hasKeyword && hasSuffix;
}

function readLineTitleId(el: IElement | undefined): string {
  if (!el) return '';
  return String(el.titleId ?? el.valueList?.[0]?.titleId ?? '').trim();
}

function readLineConceptId(el: IElement | undefined): string {
  if (!el) return '';
  return String(el.title?.conceptId ?? '').trim();
}

/** 把元素展开成字符流；TITLE / valueList / 零宽换行都摊平 */
function emitElementTokens(
  el: IElement,
  index: number,
  inherited: { isTitle: boolean; titleId: string; conceptId: string },
  out: PaperToken[],
) {
  const titleId = readLineTitleId(el) || inherited.titleId;
  const conceptId = readLineConceptId(el) || inherited.conceptId;
  const isTitle = inherited.isTitle || isCanvasTitle(el);
  const nested = el.valueList ?? [];
  if (isCanvasTitle(el) && nested.length > 0) {
    for (const child of nested) {
      emitElementTokens(child, index, { isTitle: true, titleId, conceptId }, out);
    }
    return;
  }
  const raw = el.value ?? '';
  if (!raw && nested.length > 0) {
    for (const child of nested) {
      emitElementTokens(child, index, { isTitle, titleId, conceptId }, out);
    }
    return;
  }
  for (const ch of Array.from(raw)) {
    if (ch === '\r') continue;
    out.push({
      ch: isBreakChar(ch) ? '\n' : ch,
      index,
      isTitle,
      titleId,
      conceptId,
    });
  }
}

function flattenMainToTokens(main: IElement[]): PaperToken[] {
  const out: PaperToken[] = [];
  for (let i = 0; i < main.length; i += 1) {
    const el = main[i];
    if (!el) continue;
    emitElementTokens(
      el,
      i,
      {
        isTitle: isCanvasTitle(el),
        titleId: readLineTitleId(el),
        conceptId: readLineConceptId(el),
      },
      out,
    );
  }
  return out;
}

/** 标题和「时间：」被 zip 进同一 value 时，从时间处切开 */
function findTimeSplitIndex(text: string): number {
  const idx = text.search(/时间[：:]/);
  if (idx <= 0) return -1;
  if (!looksLikeProgressTitle(compactLineText(text.slice(0, idx)))) return -1;
  return idx;
}

function tokensToLine(buf: PaperToken[], main: IElement[]): PaperLine {
  const start = buf[0]?.index ?? 0;
  const end = buf[buf.length - 1]?.index ?? start;
  const text = buf.map((row) => row.ch).join('');
  const first = buf[0];
  const seen = new Set<number>();
  const elements: IElement[] = [];
  for (const token of buf) {
    if (seen.has(token.index)) continue;
    seen.add(token.index);
    const el = main[token.index];
    if (el) elements.push(el);
  }
  return {
    startIndex: start,
    endIndex: end,
    elements,
    text,
    compact: compactLineText(text),
    isTitle: Boolean(first?.isTitle),
    titleId: first?.titleId ?? '',
    conceptId: first?.conceptId ?? '',
  };
}

function emitTokenLine(buf: PaperToken[], main: IElement[], lines: PaperLine[]) {
  if (buf.length === 0) {
    lines.push({
      startIndex: 0,
      endIndex: 0,
      elements: [],
      text: '',
      compact: '',
      isTitle: false,
      titleId: '',
      conceptId: '',
    });
    return;
  }
  const text = buf.map((row) => row.ch).join('');
  const splitAt = findTimeSplitIndex(text);
  if (splitAt > 0) {
    lines.push(tokensToLine(buf.slice(0, splitAt), main));
    lines.push(tokensToLine(buf.slice(splitAt), main));
    return;
  }
  lines.push(tokensToLine(buf, main));
}

/** 按换行 / 零宽换行切行；同一 value 里标题紧贴「时间：」也切开 */
function splitMainIntoLines(main: IElement[]): PaperLine[] {
  const tokens = flattenMainToTokens(main);
  const lines: PaperLine[] = [];
  let buf: PaperToken[] = [];
  for (const token of tokens) {
    if (token.ch === '\n') {
      emitTokenLine(buf, main, lines);
      buf = [];
      continue;
    }
    buf.push(token);
  }
  if (buf.length > 0) emitTokenLine(buf, main, lines);
  return lines;
}

/** 跳过空行，取下一个有字的行 */
function nextNonEmptyLine(
  lines: PaperLine[],
  fromIndex: number,
): PaperLine | undefined {
  for (let i = fromIndex; i < lines.length; i += 1) {
    const line = lines[i];
    if (line && line.text.replace(/\u200B/g, '').trim()) return line;
  }
  return undefined;
}

function bumpOccurrence(
  counter: Map<string, number>,
  compact: string,
  timeKey: string,
): number {
  const key = `${compact}|${timeKey}`;
  const next = (counter.get(key) ?? 0) + 1;
  counter.set(key, next);
  return next;
}

function formatEntryLabel(compact: string, recordedAt: Date | undefined): string {
  const raw = compact || '日常病程记录';
  if (!recordedAt) return raw;
  return formatProgressEntryLabel(raw, recordedAt);
}

/**
 * 已盖章收进目录；未盖章须「标题行 + 下一非空行是时间：」。
 * 封面「病程记录」无时间行不收。重复 titleId 后面的改成确定性 id。
 */
function collectProgressEntries(lines: PaperLine[]): CollectedEntry[] {
  const out: CollectedEntry[] = [];
  const usedIds = new Set<string>();
  const occurrence = new Map<string, number>();

  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i];
    if (!line) continue;
    const next = nextNonEmptyLine(lines, i + 1);
    const recordedAt = next ? parseProgressTimeLine(next.text) : undefined;
    const timeKey = recordedAt ? dayjs(recordedAt).format('YYYY-MM-DD HH:mm') : '';
    if (isProgressTimeAnchorLine(line.text)) continue;

    const stamped =
      (line.conceptId === EMR_PROGRESS_ENTRY_TITLE_CONCEPT_ID ||
        (line.isTitle &&
          line.titleId.startsWith('pn-') &&
          !line.titleId.startsWith('pn-h-'))) &&
      looksLikeProgressTitle(line.compact);

    if (stamped) {
      const occ = bumpOccurrence(occurrence, line.compact, timeKey);
      let titleId = line.titleId;
      let needsStamp = false;
      if (!titleId || usedIds.has(titleId)) {
        titleId = heuristicTitleId(line.compact, timeKey, occ);
        needsStamp = true;
      }
      usedIds.add(titleId);
      out.push({
        titleId,
        label: formatEntryLabel(line.compact, recordedAt),
        cursorIndex: line.endIndex,
        lineIndex: i,
        needsStamp,
      });
      continue;
    }

    if (!looksLikeProgressTitle(line.compact)) continue;
    if (!next || !isProgressTimeAnchorLine(next.text)) continue;

    const occ = bumpOccurrence(occurrence, line.compact, timeKey);
    const titleId = heuristicTitleId(line.compact, timeKey, occ);
    usedIds.add(titleId);
    out.push({
      titleId,
      label: formatEntryLabel(line.compact, recordedAt),
      cursorIndex: line.endIndex,
      lineIndex: i,
      needsStamp: true,
    });
  }
  return out;
}

function cloneElement(el: IElement): IElement {
  return JSON.parse(JSON.stringify(el)) as IElement;
}

/** 把一行收成 TITLE，只补 pn-entry / titleId，不改可见字和对齐 */
function wrapLineAsProgressTitle(line: PaperLine, titleId: string): IElement {
  const first = line.elements[0];
  if (line.isTitle && first) {
    const cloned = cloneElement(first);
    cloned.titleId = titleId;
    cloned.title = {
      ...(cloned.title ?? {}),
      conceptId: EMR_PROGRESS_ENTRY_TITLE_CONCEPT_ID,
    };
    delete cloned.title.deletable;
    delete cloned.title.disabled;
    for (const child of cloned.valueList ?? []) {
      child.titleId = titleId;
    }
    return cloned;
  }

  const chars: IElement[] = [];
  for (const el of line.elements) {
    const piece = collectTitleText(el);
    for (const ch of Array.from(piece)) {
      chars.push({
        value: ch,
        font: el.font ?? 'SimSun',
        size: el.size ?? 16,
        bold: el.bold === true,
        rowFlex: el.rowFlex,
        titleId,
      });
    }
  }
  const rowFlex = chars[0]?.rowFlex;
  const titleEl: IElement = {
    type: ElementType.TITLE,
    value: '',
    titleId,
    level: TitleLevel.FIRST,
    bold: false,
    title: {
      conceptId: EMR_PROGRESS_ENTRY_TITLE_CONCEPT_ID,
    },
    valueList: chars,
  };
  if (rowFlex) titleEl.rowFlex = rowFlex;
  return titleEl;
}

/** 保存/打开时给合格段补标记；已盖章且 id 不重复则原样 */
function stampProgressEntriesInMain(main: IElement[]): IElement[] {
  const lines = splitMainIntoLines(main);
  const entries = collectProgressEntries(lines);
  const replace = new Map<number, { end: number; el: IElement }>();
  for (const entry of entries) {
    if (!entry.needsStamp) continue;
    const line = lines[entry.lineIndex];
    if (!line || line.elements.length === 0) continue;
    replace.set(line.startIndex, {
      end: line.endIndex,
      el: wrapLineAsProgressTitle(line, entry.titleId),
    });
  }
  if (replace.size === 0) return main;

  const out: IElement[] = [];
  let i = 0;
  while (i < main.length) {
    const hit = replace.get(i);
    if (hit) {
      out.push(hit.el);
      i = hit.end + 1;
      continue;
    }
    const current = main[i];
    if (current) out.push(current);
    i += 1;
  }
  return out;
}

/**
 * 从 Canvas JSON 抽出病程段目录。
 * 已盖章 pn-entry 照收；未盖章则认「标题行 + 下一行时间：」。
 */
export function extractProgressNoteOutline(content: unknown): ProgressNoteOutlineEntry[] {
  const main = toEditorData(content).main ?? [];
  const entries = collectProgressEntries(splitMainIntoLines(main));
  return entries.map((row) => ({
    titleId: row.titleId,
    label: row.label,
    cursorIndex: row.cursorIndex,
  }));
}

/**
 * 给病程 JSON 里合格的手写/粘贴段补 pn-entry。
 * 不改可见文字；已有唯一标记的段不动。
 */
export function stampProgressNoteEntriesInDoc(doc: unknown): unknown {
  const data = toEditorData(doc);
  const main = stampProgressEntriesInMain(data.main ?? []);
  const nextData = {
    header: data.header ?? [],
    main,
    footer: data.footer ?? [],
  };
  if (isRecord(doc) && doc.engine === 'canvas-editor' && isRecord(doc.data)) {
    return {
      ...doc,
      data: {
        ...doc.data,
        ...nextData,
      },
    };
  }
  return wrapEditorDoc(nextData);
}

/** 续写只去掉纸面封面「病程记录」，段标题（日常/查房/首次）要留给模板自己 */
function stripProgressCoverHeading(main: IElement[]): IElement[] {
  const next = [...main];
  while (next.length > 0 && isLineBreak(next[0])) {
    next.shift();
  }
  const first = next[0];
  if (!first) return next;
  const compact = compactLineText(collectTitleText(first));
  // 封面「病程记录」才去掉；首次/日常/查房标题要留给模板
  if (!isProgressPaperHeading(first) || compact !== '病程记录') return next;
  next.shift();
  while (next.length > 0 && isLineBreak(next[0])) {
    next.shift();
  }
  return next;
}

/** 按样例字号把「时间：」行改成指定时刻，不改标题和后文 */
function buildFilledTimeElements(sample: IElement | undefined, at: Date): IElement[] {
  return Array.from(formatProgressEntryTimeLine(at)).map((ch) => ({
    value: ch,
    font: sample?.font ?? 'SimSun',
    size: sample?.size ?? 16,
    bold: sample?.bold === true,
    rowFlex: sample?.rowFlex ?? RowFlex.LEFT,
    titleId: sample?.titleId,
  }));
}

/** TITLE.valueList 里若有独立「时间：」行，换成指定时刻 */
function rewriteTimeLineInValueList(
  parts: IElement[],
  at: Date,
): IElement[] | undefined {
  let buf = '';
  let bufStart = 0;
  // 按换行切 TITLE 内的行，只改第一处「时间：」
  for (let i = 0; i <= parts.length; i += 1) {
    const el = i < parts.length ? parts[i] : undefined;
    const raw = el?.value ?? '';
    const isBreak = !el || isBreakChar(raw) || raw === '\n' || raw === '\r\n';
    if (!isBreak && el) {
      buf += collectTitleText(el);
      continue;
    }
    const trimmed = buf.replace(/\u200B/g, '').trim();
    if (PROGRESS_TIME_LINE_RE.test(trimmed)) {
      const filled = buildFilledTimeElements(parts[bufStart], at);
      return [...parts.slice(0, bufStart), ...filled, ...parts.slice(i)];
    }
    buf = '';
    bufStart = i + 1;
  }
  return undefined;
}

/** 是否为日期填写槽 */
function isDateControl(el: IElement | undefined): boolean {
  return String(el?.control?.type ?? '') === 'date';
}

/** 按控件 dateFormat 写出记录时间 */
function formatCanvasControlDate(at: Date, dateFormat?: string): string {
  const raw = (dateFormat ?? '').trim() || 'yyyy-MM-dd';
  const dayjsFmt = raw.replace(/yyyy/g, 'YYYY').replace(/dd/g, 'DD');
  return dayjs(at).format(dayjsFmt);
}

/** 把书写时刻写入日期槽 */
function writeDateControlValue(el: IElement, at: Date) {
  if (!el.control) return;
  el.control.value = [
    {
      value: formatCanvasControlDate(at, el.control.dateFormat),
      type: 'text',
      size: el.size ?? 16,
    },
  ];
}

/** 「时间：」后紧跟的日期槽回填书写时刻 */
function fillAdjacentDateControls(main: IElement[], at: Date): boolean {
  let filled = false;
  for (let i = 0; i < main.length; i += 1) {
    const el = main[i];
    const prev = i > 0 ? main[i - 1] : undefined;
    if (!el || !isDateControl(el) || !prev) continue;
    const prevText = compactLineText(String(prev.value ?? ''));
    if (!/^时间[：:]?$/.test(prevText)) continue;
    writeDateControlValue(el, at);
    filled = true;
  }
  return filled;
}

/** 模板里已有「时间：」则回填书写时间；没有就不另造一行 */
function fillProgressSnippetTimeLine(main: IElement[], at: Date): IElement[] {
  const next = main.map(cloneElement);
  // 科主任查房这类「时间：」+ 日期槽，只填槽不改标签
  if (fillAdjacentDateControls(next, at)) {
    return next;
  }
  // 先改 TITLE 内夹着的时间行，避免整块替换把段标题冲掉
  for (const el of next) {
    if (!isCanvasTitle(el) || !el.valueList?.length) continue;
    const rewritten = rewriteTimeLineInValueList(el.valueList, at);
    if (rewritten) {
      el.valueList = rewritten;
      return next;
    }
  }
  const lines = splitMainIntoLines(next);
  // 再改正文里独立的「时间：2026-12-02 08:25」行
  for (const line of lines) {
    if (!isProgressTimeLineText(line.text)) continue;
    const titlePrefix = compactLineText(line.text.replace(/时间[：:].*$/, ''));
    // 标题和时间挤在同一 TITLE 里时交给 valueList 改写，这里不再整段替换
    if (looksLikeProgressTitle(titlePrefix)) continue;
    const filled = buildFilledTimeElements(line.elements[0], at);
    next.splice(line.startIndex, line.endIndex - line.startIndex + 1, ...filled);
    return next;
  }
  return next;
}

/** 套模板/打开病程时回填「时间：」日期槽，不另造一行 */
export function fillProgressRecordedAtInDoc(content: unknown, at = new Date()): unknown {
  const data = toEditorData(content);
  const main = fillProgressSnippetTimeLine(data.main ?? [], at);
  const nextData = {
    header: data.header ?? [],
    main,
    footer: data.footer ?? [],
  };
  if (isRecord(content) && content.engine === 'canvas-editor' && isRecord(content.data)) {
    return {
      ...content,
      data: {
        ...content.data,
        ...nextData,
      },
    };
  }
  return wrapEditorDoc(nextData);
}

/**
 * 续写用的模板片段：保留段标题、时间、主诉、体查、签字。
 * 只去掉封面「病程记录」，并把「时间：」回填成书写时间。
 */
export function prepareProgressNoteSnippet(
  content: unknown,
  recordedAt = new Date(),
): IElement[] {
  const stamped = stampProgressNoteEntriesInDoc(content);
  const main = (toEditorData(stamped).main ?? []).map(cloneElement);
  const stripped = stripProgressCoverHeading(main);
  return fillProgressSnippetTimeLine(stripped, recordedAt);
}

function walkElements(list: IElement[] | undefined, visit: (el: IElement) => void) {
  if (!list?.length) return;
  for (const el of list) {
    visit(el);
    walkElements(el.valueList, visit);
    for (const row of el.trList ?? []) {
      for (const cell of row.tdList ?? []) {
        walkElements(cell.value, visit);
      }
    }
  }
}

/**
 * 打开已写病程时去掉旧稿 title.deletable=false。
 * 纸面标题允许改字、删段；侧栏仍靠 conceptId 认段。
 */
export function unlockProgressEntryTitlesInData(data: {
  header?: IElement[];
  main?: IElement[];
  footer?: IElement[];
}) {
  const unlock = (el: IElement) => {
    if (!isProgressEntryTitle(el) || !el.title) return;
    delete el.title.deletable;
    delete el.title.disabled;
  };
  walkElements(data.header, unlock);
  walkElements(data.main, unlock);
  walkElements(data.footer, unlock);
  return data;
}

/** 插入用的病程标题：居中、不加粗、字间空格。纸面可改可删 */
export function buildProgressEntryTitleElement(
  label: string,
  titleId = nextProgressTitleId(),
): IElement {
  const text = spaceProgressPaperTitle(label);
  return {
    type: ElementType.TITLE,
    value: '',
    titleId,
    level: TitleLevel.FIRST,
    bold: false,
    rowFlex: RowFlex.CENTER,
    title: {
      conceptId: EMR_PROGRESS_ENTRY_TITLE_CONCEPT_ID,
    },
    valueList: Array.from(text).map((ch) => ({
      value: ch,
      font: 'SimSun',
      size: 16,
      bold: false,
      rowFlex: RowFlex.CENTER,
      titleId,
    })),
  };
}

/** 纸面「时间：」行，逐字左对齐、小四宋体 */
export function buildProgressEntryTimeElements(at = new Date()): IElement[] {
  const text = formatProgressEntryTimeLine(at);
  return Array.from(text).map((ch) => ({
    value: ch,
    font: 'SimSun',
    size: 16,
    bold: false,
    rowFlex: RowFlex.LEFT,
  }));
}

/** 从已打开编辑器读目录（盖章段 + 标题/时间行启发式） */
export function listProgressOutlineFromCommand(
  command: Command | null | undefined,
): ProgressNoteOutlineEntry[] {
  if (!command) return [];
  return extractProgressNoteOutline({
    engine: 'canvas-editor',
    schema: 'v1',
    data: command.getValue?.({ extraPickAttrs: PROGRESS_TITLE_PICK_ATTRS })?.data,
  });
}

/**
 * 在文末（或文首）插入居中标题 + 左对齐时间行，可选再跟模板片段。
 * 产品续写已改走 insertProgressNoteSnippet；本函数留给单测构造 pn-entry 标题。
 */
export function insertProgressNoteEntry(
  command: Command,
  options: {
    title: string;
    recordedAt?: Date;
    body?: IElement[];
    prepend?: boolean;
  },
): string {
  const titleId = nextProgressTitleId();
  const titleEl = buildProgressEntryTitleElement(options.title, titleId);
  const timeEls = buildProgressEntryTimeElements(options.recordedAt ?? new Date());
  const body = options.body ?? [];
  command.executeSetZone(EditorZone.MAIN);
  const chunk: IElement[] = [
    { value: '\n' },
    titleEl,
    { value: '\n', rowFlex: RowFlex.LEFT },
    ...timeEls,
    { value: '\n', rowFlex: RowFlex.LEFT },
    ...body,
  ];
  command.executeAppendElementList(
    chunk,
    options.prepend ? { isPrepend: true } : undefined,
  );
  command.executeForceUpdate?.();
  return titleId;
}

/**
 * 把病程模板片段贴到文末。返回新段 titleId（模板无标题则空串）。
 */
export function insertProgressNoteSnippet(
  command: Command,
  elements: IElement[],
  prepend = false,
): string {
  if (elements.length === 0) return '';
  command.executeSetZone(EditorZone.MAIN);
  command.executeAppendElementList(
    [{ value: '\n' }, ...elements],
    prepend ? { isPrepend: true } : undefined,
  );
  command.executeForceUpdate?.();
  const entries = listProgressOutlineFromCommand(command);
  return entries[entries.length - 1]?.titleId ?? '';
}

/**
 * 跳到病程段标题。
 * 已盖章走目录；手写/粘贴段没有 titleId 目录时落到该行元素下标。
 */
export function locateProgressNoteEntry(
  command: Command | null | undefined,
  titleId: string,
): boolean {
  const id = titleId.trim();
  if (!command || !id) return false;
  const hit = listProgressOutlineFromCommand(command).find((row) => row.titleId === id);
  command.executeSetZone(EditorZone.MAIN);
  command.executeLocationCatalog(id);
  const cursor = hit?.cursorIndex;
  if (cursor != null && cursor >= 0) {
    command.executeSetRange(cursor, cursor);
    return true;
  }
  return Boolean(hit);
}
