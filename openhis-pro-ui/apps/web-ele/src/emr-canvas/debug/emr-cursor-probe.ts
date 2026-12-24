/**
 * 病历光标乱跳定位探针（仅压测页使用）。
 * 包住 drawCursor / moveCursorToVisible / 滚动容器 scroll，
 * 用来回答：跳回光标页时，是哪条调用栈打的。
 */

import type { IEditorData, IElement } from '@hufe921/canvas-editor';

import { fill, nl, t } from '#/emr-canvas/templates/canvas-kit';

export type ProbeKind =
  | 'drawCursor'
  | 'moveCursorToVisible'
  | 'host.scroll'
  | 'host.scrollTo'
  | 'host.scrollTop'
  | 'unexpected-yank';

export interface ProbeLogItem {
  at: string;
  kind: ProbeKind;
  detail: string;
  isFocus?: boolean;
  fromTop: number;
  toTop: number;
  cursorPage: number | null;
  stackHit: string;
  /** 是否把滚动拽向光标所在页 */
  towardCursor: boolean;
}

export interface ProbeHandle {
  logs: ProbeLogItem[];
  yankCount: number;
  drawCursorFocusTrue: number;
  drawCursorFocusFalse: number;
  dispose: () => void;
  markExpectedScroll: () => void;
  getCursorPage: () => number | null;
  getScrollTop: () => number;
  /** 默认 isFocus:true，用来做阳性对照 */
  yankDrawCursor: () => void;
  /** 在各页 canvas 上派发 mousemove，模拟扫填写槽 */
  sweepFillHover: () => void;
}

interface CursorApi {
  drawCursor: (opt?: { isShow?: boolean; isFocus?: boolean; isBlink?: boolean }) => void;
  moveCursorToVisible: (payload: unknown) => void;
}

interface DrawApi {
  getCursor: () => CursorApi;
  getPageContainer?: () => HTMLElement;
}

export interface EmrProbeEditor {
  getDraw?: () => DrawApi;
  command?: {
    getCursorPosition?: () => { pageNo?: number } | null;
    executeSetRange?: (startIndex: number, endIndex: number) => void;
    executeFocus?: (payload?: { range?: { startIndex: number; endIndex: number } }) => void;
  };
}

const MAX_LOG = 80;
const YANK_PX = 36;

/** 从堆栈里抽出最可能的业务/库符号 */
function stackHit(stack: string): string {
  const lines = stack.split('\n').map((line) => line.trim());
  for (const line of lines) {
    if (line.includes('restoreEmrCursorAfterHover')) return 'FILL restoreEmrCursorAfterHover';
    if (line.includes('paintFillControlHover')) return 'B 层 paintFillControlHover';
    if (line.includes('applyEmrFillHoverFromEvent')) return 'FILL applyEmrFillHoverFromEvent';
    if (line.includes('moveCursorToVisible')) return '库 moveCursorToVisible';
    if (line.includes('drawCursor')) return '库 drawCursor';
    if (line.includes('setCursor')) return '库 setCursor / render';
    if (line.includes('restoreScrollPosition')) return 'B 层 restoreScrollPosition';
    if (line.includes('executeFocus')) return 'executeFocus';
  }
  const useful = lines.find(
    (line) =>
      line.includes('emr-canvas') ||
      line.includes('canvas-editor') ||
      line.includes('CanvasEmr'),
  );
  return useful ? useful.slice(0, 140) : (lines[2] ?? lines[0] ?? 'unknown').slice(0, 140);
}

/** 生成约 5 页正文，每隔几行插一个填写槽（悬停补光标的触发点） */
export function buildCursorProbeDocument(): IEditorData {
  const main: IElement[] = [
    t('光标跳页压测稿。先点「钉光标到第2页」，再开自动滚动。'),
    nl(),
  ];
  // 小四 1.5 倍约 31px/行，A4 正文约 30 行/页；160 行足够 5 页
  for (let index = 0; index < 160; index += 1) {
    const lineNo = index + 1;
    main.push(t(`第${lineNo}行 病程压测文本，用于撑开分页。`));
    if (index % 7 === 0) {
      main.push(t(' 槽：'), fill(`填写槽${lineNo}`));
    }
    main.push(nl());
  }
  return { header: [], main, footer: [] };
}

/** 挂到编辑器实例和滚动容器上；dispose 必须成对调用 */
export function attachEmrCursorProbe(editor: EmrProbeEditor, host: HTMLElement): ProbeHandle {
  const logs: ProbeLogItem[] = [];
  const unbind: Array<() => void> = [];
  let yankCount = 0;
  let drawCursorFocusTrue = 0;
  let drawCursorFocusFalse = 0;
  let expectedScrollUntil = 0;
  let lastTop = host.scrollTop;
  let lastYankAt = 0;
  let lastSuspectAt = 0;

  const draw = editor.getDraw?.();
  if (!draw) {
    throw new Error('编辑器 getDraw 不可用，无法挂探针');
  }
  const cursor = draw.getCursor();

  /** 当前光标页（0 起）；读不到则 null */
  function getCursorPage(): number | null {
    const pageNo = editor.command?.getCursorPosition?.()?.pageNo;
    return typeof pageNo === 'number' ? pageNo : null;
  }

  /** 把一条记录推进环形日志 */
  function pushLog(item: Omit<ProbeLogItem, 'at'>): void {
    logs.unshift({
      ...item,
      at: new Date().toISOString().slice(11, 23),
    });
    if (logs.length > MAX_LOG) logs.pop();
    const payload = {
      ...item,
      at: logs[0]?.at,
    };
    const bag = window as Window & { __EMR_CURSOR_PROBE__?: ProbeLogItem[] };
    bag.__EMR_CURSOR_PROBE__ = logs.slice();
    if (item.kind === 'unexpected-yank') {
      console.warn('[emr-cursor-probe] YANK', payload);
    }
  }

  /** 滚动是否把视口拽回光标页（scrollTop 变小且光标在更上面） */
  function towardCursor(fromTop: number, toTop: number): boolean {
    const page = getCursorPage();
    if (page == null) return toTop < fromTop;
    if (page <= 0) return toTop < fromTop;
    return toTop < fromTop;
  }

  /** 非探针自己滚、且幅度够大 → 记一次意外拽回 */
  function noteIfYank(kind: ProbeKind, fromTop: number, toTop: number, stack: string, detail: string): void {
    const delta = toTop - fromTop;
    if (Date.now() < expectedScrollUntil) return;
    if (Math.abs(delta) < YANK_PX) return;
    if (!towardCursor(fromTop, toTop)) return;
    if (Date.now() - lastYankAt < 60) return;
    lastYankAt = Date.now();
    yankCount += 1;
    pushLog({
      kind: 'unexpected-yank',
      detail: `${kind} Δ${Math.round(delta)} ${detail}`,
      fromTop,
      toTop,
      cursorPage: getCursorPage(),
      stackHit: stackHit(stack),
      towardCursor: true,
    });
  }

  const origDraw = cursor.drawCursor.bind(cursor);
  cursor.drawCursor = (opt) => {
    const isFocus = opt?.isFocus !== false;
    if (isFocus) {
      drawCursorFocusTrue += 1;
      lastSuspectAt = Date.now();
    } else drawCursorFocusFalse += 1;
    const fromTop = host.scrollTop;
    const stack = new Error('drawCursor').stack ?? '';
    pushLog({
      kind: 'drawCursor',
      detail: `isFocus=${isFocus} isShow=${opt?.isShow !== false}`,
      isFocus,
      fromTop,
      toTop: fromTop,
      cursorPage: getCursorPage(),
      stackHit: stackHit(stack),
      towardCursor: false,
    });
    origDraw(opt);
    const toTop = host.scrollTop;
    if (toTop !== fromTop) {
      noteIfYank('drawCursor', fromTop, toTop, stack, `isFocus=${isFocus}`);
    }
  };
  unbind.push(() => {
    cursor.drawCursor = origDraw;
  });

  const origMove = cursor.moveCursorToVisible.bind(cursor);
  cursor.moveCursorToVisible = (payload) => {
    const fromTop = host.scrollTop;
    const stack = new Error('moveCursorToVisible').stack ?? '';
    lastSuspectAt = Date.now();
    origMove(payload);
    const toTop = host.scrollTop;
    pushLog({
      kind: 'moveCursorToVisible',
      detail: `Δ${Math.round(toTop - fromTop)}`,
      fromTop,
      toTop,
      cursorPage: getCursorPage(),
      stackHit: stackHit(stack),
      towardCursor: towardCursor(fromTop, toTop),
    });
    noteIfYank('moveCursorToVisible', fromTop, toTop, stack, '');
  };
  unbind.push(() => {
    cursor.moveCursorToVisible = origMove;
  });

  const origScroll = host.scroll.bind(host);
  host.scroll = ((...args: unknown[]) => {
    const fromTop = host.scrollTop;
    const stack = new Error('host.scroll').stack ?? '';
    const result = origScroll(...(args as []));
    const toTop = host.scrollTop;
    pushLog({
      kind: 'host.scroll',
      detail: String(args[0]),
      fromTop,
      toTop,
      cursorPage: getCursorPage(),
      stackHit: stackHit(stack),
      towardCursor: towardCursor(fromTop, toTop),
    });
    noteIfYank('host.scroll', fromTop, toTop, stack, '');
    return result;
  }) as typeof host.scroll;
  unbind.push(() => {
    host.scroll = origScroll;
  });

  const origScrollTo = host.scrollTo.bind(host);
  host.scrollTo = ((...args: unknown[]) => {
    const fromTop = host.scrollTop;
    const stack = new Error('host.scrollTo').stack ?? '';
    const result = origScrollTo(...(args as []));
    const toTop = host.scrollTop;
    if (Math.abs(toTop - fromTop) >= YANK_PX) {
      pushLog({
        kind: 'host.scrollTo',
        detail: String(args[0]),
        fromTop,
        toTop,
        cursorPage: getCursorPage(),
        stackHit: stackHit(stack),
        towardCursor: towardCursor(fromTop, toTop),
      });
      noteIfYank('host.scrollTo', fromTop, toTop, stack, '');
    }
    return result;
  }) as typeof host.scrollTo;
  unbind.push(() => {
    host.scrollTo = origScrollTo;
  });

  /** 用户/程序滚动后核对：没有 expected 标记却朝光标跳 */
  function onHostScroll(): void {
    const toTop = host.scrollTop;
    const fromTop = lastTop;
    lastTop = toTop;
    if (Date.now() < expectedScrollUntil) return;
    if (Date.now() - lastSuspectAt > 200) return;
    if (Math.abs(toTop - fromTop) < YANK_PX) return;
    if (!towardCursor(fromTop, toTop)) return;
    if (Date.now() - lastYankAt < 60) return;
    lastYankAt = Date.now();
    const stack = new Error('scroll-event').stack ?? '';
    yankCount += 1;
    pushLog({
      kind: 'unexpected-yank',
      detail: `scroll 事件 Δ${Math.round(toTop - fromTop)}`,
      fromTop,
      toTop,
      cursorPage: getCursorPage(),
      stackHit: stackHit(stack),
      towardCursor: true,
    });
  }
  host.addEventListener('scroll', onHostScroll, { passive: true });
  unbind.push(() => host.removeEventListener('scroll', onHostScroll));

  /** 在每页纸面中部派发 mousemove，逼出 FILL 悬停补光标 */
  function sweepFillHover(): void {
    try {
      const page = draw.getPageContainer?.() ?? host;
      const canvases = page.querySelectorAll('canvas[data-index]');
      for (const node of canvases) {
        const box = node.getBoundingClientRect();
        if (box.height < 8) continue;
        const evt = new MouseEvent('mousemove', {
          bubbles: true,
          cancelable: true,
          clientX: box.left + Math.min(120, box.width / 2),
          clientY: box.top + Math.min(80, box.height / 2),
          view: window,
        });
        node.dispatchEvent(evt);
        page.dispatchEvent(evt);
      }
    } catch (err) {
      console.error('[emr-cursor-probe] sweepFillHover', err);
    }
  }

  return {
    logs,
    get yankCount() {
      return yankCount;
    },
    get drawCursorFocusTrue() {
      return drawCursorFocusTrue;
    },
    get drawCursorFocusFalse() {
      return drawCursorFocusFalse;
    },
    dispose() {
      for (const fn of unbind) fn();
    },
    markExpectedScroll() {
      expectedScrollUntil = Date.now() + 32;
      lastTop = host.scrollTop;
    },
    getCursorPage,
    getScrollTop() {
      return host.scrollTop;
    },
    yankDrawCursor() {
      cursor.drawCursor();
    },
    sweepFillHover,
  };
}
