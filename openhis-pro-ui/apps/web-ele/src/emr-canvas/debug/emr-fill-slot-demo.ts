/**
 * 填写槽五档边界 demo 稿（仅 /demo/emr-fill-slot-edge）。
 */
import {
  ControlType,
  ElementType,
  type IEditorData,
  type IElement,
} from '@hufe921/canvas-editor';

import { FILL_CONTROL_CHROME } from '#/emr-canvas/utils/canvas-controls';
import { nl, t } from '#/emr-canvas/templates/canvas-kit';
import {
  classifyFillSlot,
  findFillSpan,
  isFillContentComp,
  isFillEditingIndex,
  isFillPostfixComp,
  isFillPrefixComp,
  type FillSlotElement,
  type FillSlotInfo,
  type FillSpan,
} from '#/emr-canvas/utils/emr-fill-slot-edge';

export const DEMO_SLOT_123_KEY = 'demo-slot-123';
export const DEMO_SLOT_EMPTY_KEY = 'demo-slot-empty';
export const DEMO_SLOT_ONE_KEY = 'demo-slot-one';

export interface FillSlotJump {
  title: string;
  index: number;
}

interface ClassifyFn {
  (list: FillSlotElement[], index: number): Pick<
    FillSlotInfo,
    'stop' | 'typing' | 'controlId' | 'component'
  >;
}

/** 展开表上 type 可能空，按 controlId 仍能找回整段 */
function findSpanByControlId(list: FillSlotElement[], index: number): FillSpan | null {
  const id = list[index]?.controlId;
  if (!id) return null;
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

function textFill(conceptId: string, placeholder: string, text?: string): IElement {
  return {
    type: ElementType.CONTROL,
    value: '',
    control: {
      type: ControlType.TEXT,
      value: text ? Array.from(text).map((ch) => ({ value: ch })) : null,
      placeholder,
      conceptId,
      ...FILL_CONTROL_CHROME,
      underline: false,
      border: false,
    },
  };
}

/** 尺子稿：空槽、单字、|123|、长段、紧挨两槽 */
export function buildFillSlotDemoDocument(): IEditorData {
  const main: IElement[] = [
    t('填写槽边界尺子。竖线是槽的栅栏：内侧改元数据，外侧写正文。'),
    nl(),
    t('1. 空槽（内部只有一档，一次方向键进出）：前'),
    textFill(DEMO_SLOT_EMPTY_KEY, '空槽'),
    t('后。'),
    nl(),
    t('2. 单字 |3|（槽内末一次 Right 出槽）：前'),
    textFill(DEMO_SLOT_ONE_KEY, '单字', '3'),
    t('后。'),
    nl(),
    t('3. 尺子 |123|（从 2 后要两次 Right 才出槽）：前'),
    textFill(DEMO_SLOT_123_KEY, '123', '123'),
    t('后。点 3 和右竖线之间=槽内末；点竖线外面=槽外右写正文。'),
    nl(),
    t('4. 长段（头尾竖线只在整段两端）：前'),
    textFill(
      'demo-slot-long',
      '长段',
      '现病史这是一段较长的元数据填写内容，用来看换行后仍只认整段槽头槽尾，方向键按字走、出槽仍停在整段最后一个字的内侧。',
    ),
    t('后。'),
    nl(),
    t('5. 两槽紧挨：'),
    textFill('demo-slot-a', '甲', '甲'),
    textFill('demo-slot-b', '乙', '乙'),
    t('中间没有正文。'),
    nl(),
    t('验收：光标看起来在槽外时，打字必须进正文；看起来在槽内（含贴着右竖线内侧）时，打字必须进元数据。不要出现槽后大块空白。'),
  ];
  return { header: [], main, footer: [] };
}

/** 从展开后的元素表里找某槽各档 index */
export function listFillSlotJumps(
  list: FillSlotElement[],
  conceptId: string,
): FillSlotJump[] {
  const hit = list.findIndex(
    (el) => String(el.control?.conceptId || '') === conceptId && !!el.controlId,
  );
  if (hit < 0) return [];
  const span = findFillSpan(list, hit) ?? findSpanByControlId(list, hit);
  if (!span) return [];
  const jumps: FillSlotJump[] = [];
  const outerLeft = span.prefixStart >= 0 ? span.prefixStart - 1 : span.start - 1;
  if (outerLeft >= 0) jumps.push({ title: '槽外左', index: outerLeft });
  if (span.prefixStart >= 0) jumps.push({ title: '槽内起', index: span.prefixStart });
  if (span.firstContent >= 0 && span.firstContent !== span.lastContent) {
    jumps.push({ title: '1后', index: span.firstContent });
  }
  if (
    span.lastContent > span.firstContent + 1 &&
    span.firstContent >= 0
  ) {
    jumps.push({ title: '2后', index: span.firstContent + 1 });
  }
  if (span.lastContent >= 0) jumps.push({ title: '槽内末', index: span.lastContent });
  if (span.postfixStart >= 0) jumps.push({ title: '槽外右', index: span.postfixStart });
  return jumps;
}

export interface LiveFillSlotView {
  index: number;
  stop: string;
  label: string;
  typing: string;
  component: string;
  controlId: string;
  editing: boolean;
  patched: boolean;
}

/** 读当前折叠光标档位；优先用已打进库的 classify */
export function readLiveFillSlot(list: FillSlotElement[], index: number): LiveFillSlotView {
  const bag = window as Window & {
    __EMR_CLASSIFY_FILL_SLOT__?: ClassifyFn;
  };
  const patched = typeof bag.__EMR_CLASSIFY_FILL_SLOT__ === 'function';
  const raw = patched
    ? bag.__EMR_CLASSIFY_FILL_SLOT__(list, index)
    : classifyFillSlot(list, index);
  const info = classifyFillSlot(list, index);
  return {
    index,
    stop: raw.stop,
    label: info.label,
    typing: raw.typing === 'metadata' ? '元数据' : '正文',
    component: String(raw.component || info.component || ''),
    controlId: String(raw.controlId || info.controlId || ''),
    editing: isFillEditingIndex(list, index),
    patched,
  };
}
