<script setup lang="ts">
import {
  nextTick,
  onActivated,
  onBeforeUnmount,
  onDeactivated,
  onMounted,
  reactive,
  ref,
  shallowRef,
  watch,
} from 'vue';

import Editor, {
  ControlComponent,
  ControlType,
  EditorMode,
  EditorZone,
  ElementType,
  PageMode,
  PaperDirection,
  RenderMode,
  type Command,
  type ICatalog,
  type ICatalogItem,
  type IContextMenuContext,
  type IEditorData,
  type IElement,
  type IRangeStyle,
  type IRegisterContextMenu,
} from '@hufe921/canvas-editor'; // fill-chrome v17 idle #f0f8ff α1；悬停/编辑无底+头尾竖线；五档边界 V5；字锐化 ≥2x + SHARP
import docxPlugin from '@hufe921/canvas-editor-plugin-docx';
import { ElMessage } from 'element-plus';

import CanvasWordToolbar from '#/emr-canvas/components/canvas-word-toolbar.vue';
import FindReplaceDialog, {
  type FindReplaceTab,
} from '#/emr-canvas/components/FindReplaceDialog.vue';
import MetadataQuickInsertPopover from '#/emr-canvas/components/MetadataQuickInsertPopover.vue';
import MetadataSidebar from '#/emr-canvas/components/MetadataSidebar.vue';
import {
  DEMO_PATIENT_METADATA,
  parseEmrMetaDragPayload,
  type EmrMetadataField,
} from '#/emr-canvas/constants/emr-metadata';
import {
  EDITOR_MODE_OPTIONS,
  PAGE_MODE_OPTIONS,
  PAPER_DIRECTION_OPTIONS,
  PAPER_SIZE_OPTIONS,
} from '#/emr-canvas/constants/word-ribbon';
/** 须 `#/` 导入，院点才能 override 去掉「共几页」 */
import { EMR_CANVAS_PAGE_NUMBER_FORMAT } from '#/emr-canvas/emr-page-number.config';
/** 外挂样式：院点 override 生产包 scoped 会丢，ribbon/纸面布局靠相对路径 css */
import '../styles/office-ribbon.css';
import './canvas-emr-editor.css';
import { useEmrMetadataCatalog } from '#/emr-canvas/composables/use-emr-metadata-catalog';
import { applyMetadataValues, withHospitalMetadata } from '#/emr-canvas/utils/apply-metadata';
import { FILL_CONTROL_PLACEHOLDER_COLOR } from '#/emr-canvas/utils/canvas-controls';
import { emptyCanvasData, toPlainEditorData } from '#/emr-canvas/utils/emr-content';
import { unlockProgressEntryTitlesInData } from '#/emr-canvas/utils/progress-note-outline';
import {
  captureCanvasInsertRange,
  insertCanvasImportText,
  isValidCanvasRange,
  type CanvasPasteCharStyle,
} from '#/emr-canvas/utils/insert-canvas-import-text';
import {
  bindSeparatorDrag,
  hitSeparator,
  isSeparatorDragging,
} from '#/emr-canvas/utils/separator-drag';
import { extractMetadataPrefillKeyword } from '#/emr-canvas/utils/metadata-prefill';
import { meta, replaceHeaderHospitalTitle } from '#/emr-canvas/templates/canvas-kit';
import { isMetaChoiceField } from '#/emr-canvas/utils/prompt-meta-choice-display';
import {
  canUseClipboardReadApi,
  clipboardDataToPlainText,
  clipboardLooksLikeImagePaste,
  ensureEmrPasteCache,
  isCanvasEditorInternalClipboard,
  pastePayloadToPlainText,
  resolveEmrPastePayload,
  tryNativePasteOnAgent,
} from '#/utils/emr-paste-bridge';

defineOptions({ name: 'CanvasEmrEditor' });

const { loadCatalog: loadMetadataCatalog } = useEmrMetadataCatalog();

interface Props {
  modelValue?: IEditorData;
  /** 患者/就诊元数据；不传则用实验室演示患者 */
  metadataValues?: Record<string, string>;
  /** 打开纸面后是否自动带入元数据 */
  autoApplyMetadata?: boolean;
  /**
   * autoApply 是否强盖已有控件值。
   * 医生站须 false：只填空槽，避免打开历史/切 Tab 把接诊人、就诊日、诊断盖掉。
   * 模板设计器可 true。
   */
  autoApplyOverwrite?: boolean;
  /** 是否展示左侧元数据栏；医生站书写不需要 */
  showMetadataSidebar?: boolean;
  /**
   * 是否启用 F2 元数据快捷插入浮层（单手可按）。
   * 仅模版设计器开启；医生站默认 false。
   */
  enableMetadataQuickInsert?: boolean;
  /** 元数据栏是否展示「带入当前患者」 */
  showApplyPatient?: boolean;
  /**
   * 写病历运行时约束：allowDelete=false 不可删、按目录只读。
   * 模版设计器须 false（可自由删槽）；必填红/绿点两边都画。
   * 医生站 true。
   */
  enforceMetadataRuntimeLocks?: boolean;
  /** 只读：查看模板时禁止改稿 */
  readOnly?: boolean;
  /** 站内操作列位置：默认右侧 */
  stationPosition?: 'start' | 'end';
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: () => emptyCanvasData(),
  metadataValues: () => ({ ...DEMO_PATIENT_METADATA }),
  autoApplyMetadata: false,
  autoApplyOverwrite: true,
  showMetadataSidebar: true,
  enableMetadataQuickInsert: false,
  showApplyPatient: true,
  enforceMetadataRuntimeLocks: false,
  readOnly: false,
  stationPosition: 'end',
});

const emit = defineEmits<{
  change: [];
}>();

const hostRef = ref<HTMLDivElement | null>(null);
const editorRef = shallowRef<Editor | null>(null);
const command = shallowRef<Command | null>(null);
const EMR_META_CHOICE_MENU_KEY = 'emr-meta-choice-display';
const EMR_PASTE_KEEP_SOURCE_KEY = 'emr-paste-keep-source';
/** 右键打开菜单时的选区；点「粘贴」时直播选区可能已丢 */
let contextMenuRange: ReturnType<typeof captureCanvasInsertRange> = null;
/** 下一次粘贴放行库（Ctrl+Shift+V / 右键保留源格式）；超时自动清，避免粘到下次 Ctrl+V */
let pasteKeepSourceOnce = false;
let pasteKeepSourceTimer = 0;

declare global {
  interface Window {
    /** canvas-editor patch：SELECT 下拉仅左键（mousedown 里写入 button） */
    __EMR_LAST_POINTER_BUTTON__?: number;
  }
}

/** 右键菜单打开前记下选区（点菜单项时直播选区可能已丢） */
function onEditorContextMenuCapture() {
  contextMenuRange = captureCanvasInsertRange(command.value ?? editorRef.value?.command);
}
/** 光标所在表格 id；离开表格后清空，工具栏用它改边框 */
const activeTableId = ref('');
const showFind = ref(false);
const findTab = ref<FindReplaceTab>('replace');
/** 每次打开查找/替换递增，驱动浮层重新带入选区并抢回输入焦点 */
const findOpenSession = ref(0);
const showMetaQuickInsert = ref(false);
/** 每次 F2 递增：已开浮层时也能刷新预填并抢焦 */
const metaQuickOpenSession = ref(0);
const metaQuickSeed = ref('');
const metaQuickAnchor = ref({ left: 120, top: 120 });
/** 打开快捷插入前冻结的落点，选中后回焦再插 */
let metaQuickInsertRange: ReturnType<typeof captureCanvasInsertRange> = null;
const showCatalog = ref(false);
const catalog = ref<ICatalog>([]);
const pageMode = ref(PageMode.PAGING);
const paperDirection = ref(PaperDirection.VERTICAL);
const editorMode = ref(EditorMode.EDIT);
const paperLabel = ref('A4');
const wordCount = ref(0);
const pageCount = ref(1);
const visiblePages = ref('1');
const currentPage = ref(1);
const cursorRow = ref(0);
const cursorCol = ref(0);
const scalePercent = ref(100);
const zoneLabel = ref('正文');

const rangeStyle = reactive<IRangeStyle>({
  type: null,
  undo: false,
  redo: false,
  painter: false,
  font: 'SimSun',
  size: 16,
  bold: false,
  italic: false,
  underline: false,
  strikeout: false,
  color: '#000000',
  highlight: null,
  rowFlex: null,
  rowMargin: 1.5,
  spacingBefore: 0,
  spacingAfter: 0,
  indentLeft: 0,
  indentRight: 0,
  indentFirstLine: 0,
  tabStops: null,
  dashArray: [],
  level: null,
  listType: null,
  listStyle: null,
  groupIds: null,
  textDecoration: null,
});

/** 空白纸不动；模板页眉占位「医院名称」在进编辑器前换成元数据院名 */
function dataForEditor(data: IEditorData | undefined): IEditorData {
  const plain = toPlainEditorData(data, {
    enforceMetadataRuntimeLocks: props.enforceMetadataRuntimeLocks === true,
  });
  unlockProgressEntryTitlesInData(plain);
  if (!props.autoApplyMetadata) return plain;
  const hospital = String(withHospitalMetadata(props.metadataValues).hospitalName ?? '').trim();
  if (!hospital) return plain;
  return {
    ...plain,
    header: replaceHeaderHospitalTitle(plain.header ?? [], hospital),
  };
}

function getData(): IEditorData {
  // titleId 默认会被 getValue 丢掉；病程段目录定位必须带上
  const data = editorRef.value?.command.getValue({
    extraPickAttrs: ['titleId', 'id', 'title'],
  })?.data;
  if (data && Array.isArray(data.main)) {
    return {
      header: data.header ?? [],
      main: data.main,
      footer: data.footer ?? [],
    };
  }
  return emptyCanvasData();
}

type CanvasViewport = {
  left: number;
  top: number;
  range: ReturnType<typeof captureCanvasInsertRange>;
};

let rememberedViewport: CanvasViewport = { left: 0, top: 0, range: null };
let lastUserScroll = { left: 0, top: 0 };
let userInteracting = false;
/** 按住指针（含拖滚动条）：清零滚动不能当成「库把滚动清 0」 */
let hostPointerHeld = false;
let restoringViewport = false;
let viewportHoldCount = 0;
let viewportRestoreTimers: number[] = [];
let restoreToken = 0;
/** 最近一次用户编辑/点选时间；写稿护栏内禁止任何 restore 抢光标 */
let lastUserEditAt = 0;
const USER_EDIT_GUARD_MS = 2500;

function isHostLive(el: HTMLElement | null): el is HTMLElement {
  if (!el || !el.isConnected) return false;
  if (el.clientHeight < 8) return false;
  const pane = el.closest('.ip-station-panels__emr, .medical-record-form__editor-pane');
  if (pane instanceof HTMLElement) {
    if (
      pane.classList.contains('ip-station-panels__emr') &&
      !pane.classList.contains('is-active')
    ) {
      return false;
    }
    if (
      pane.classList.contains('medical-record-form__editor-pane') &&
      !pane.classList.contains('medical-record-form__editor-pane--active')
    ) {
      return false;
    }
  }
  const style = getComputedStyle(el);
  return style.display !== 'none' && style.visibility !== 'hidden';
}

function isMeaningfulViewport(pos?: CanvasViewport | null): pos is CanvasViewport {
  if (!pos) return false;
  if (pos.top > 0 || pos.left > 0) return true;
  // 停在页首但光标不在开头时，仍视为有效视口
  return Boolean(pos.range && pos.range.startIndex >= 0 && pos.range.endIndex >= 0);
}

function cancelViewportRestore() {
  restoreToken += 1;
  for (const t of viewportRestoreTimers) window.clearTimeout(t);
  viewportRestoreTimers = [];
}

/** 用户正在写/点：取消延时恢复，并开启写稿护栏 */
function noteUserEdit() {
  lastUserEditAt = Date.now();
  cancelViewportRestore();
}

function isUserActivelyEditing() {
  return Date.now() - lastUserEditAt < USER_EDIT_GUARD_MS;
}

/**
 * 记下当前滚动，并标成用户在滚。
 * 滚轮只挡一帧；按住指针时一直挡到 pointerup，避免拖到顶部被当成库清零。
 */
function rememberHostScroll() {
  const el = hostRef.value;
  if (isHostLive(el)) {
    lastUserScroll = { left: el.scrollLeft, top: el.scrollTop };
  }
}

/**
 * 用户正在滚/点：立刻取消延时恢复。
 * 否则 80/200ms 的 executeFocus 会把正在写的光标拽回旧位。
 */
function markUserScrollIntent() {
  noteUserEdit();
  userInteracting = true;
  rememberHostScroll();
  if (hostPointerHeld) return;
  window.requestAnimationFrame(() => {
    if (hostPointerHeld) return;
    rememberHostScroll();
    userInteracting = false;
  });
}

/** 按下纸面/滚动条：整段拖拽都算用户在滚 */
function onHostPointerDown() {
  hostPointerHeld = true;
  markUserScrollIntent();
}

/** 松开指针：把当前滚动（含已到顶部的 0）记成用户意图 */
function onHostPointerRelease() {
  if (!hostPointerHeld) return;
  hostPointerHeld = false;
  rememberHostScroll();
  userInteracting = false;
}

/** 会改纸面的按键才算用户动手，方向键/F 键不放行程序写纸窗口 */
function isContentEditingKey(evt: KeyboardEvent): boolean {
  if (evt.key === 'Shift' || evt.key === 'Control' || evt.key === 'Alt' || evt.key === 'Meta') {
    return false;
  }
  if (evt.key === 'Escape' || evt.key === 'Tab' || evt.key === 'CapsLock') return false;
  if (evt.key.startsWith('Arrow') || evt.key === 'Home' || evt.key === 'End') return false;
  if (evt.key === 'PageUp' || evt.key === 'PageDown') return false;
  if (/^F\d{1,2}$/.test(evt.key)) return false;
  return true;
}

/** 用户动手改纸：立刻放行后续 contentChange，避免打开/带入窗口把真改吃掉 */
function markUserContentEditIntent() {
  userContentEditIntent = true;
  ignoreUserChangeUntil = 0;
}

/** 用户是否动过纸面（打字/粘贴/插入元数据）；引擎补点不算 */
function hasUserEdited(): boolean {
  return userContentEditIntent;
}

/** 键盘输入：写稿护栏 + 取消视口抢焦（IME 组字过程不打断视口，但仍记动手） */
function markUserEditIntent(evt: KeyboardEvent) {
  if (!evt.isComposing) {
    noteUserEdit();
  }
  if (isContentEditingKey(evt)) {
    markUserContentEditIntent();
  }
}

function snapshotViewport() {
  if (restoringViewport || viewportHoldCount > 0) return;
  const el = hostRef.value;
  if (!isHostLive(el)) return;
  rememberedViewport = {
    left: el.scrollLeft,
    top: el.scrollTop,
    range: captureCanvasInsertRange(command.value),
  };
  if (userInteracting || el.scrollTop > 0 || el.scrollLeft > 0) {
    lastUserScroll = { left: el.scrollLeft, top: el.scrollTop };
  }
}

function onHostScroll() {
  if (restoringViewport || viewportHoldCount > 0) return;
  const el = hostRef.value;
  if (!isHostLive(el)) return;
  if (userInteracting || el.scrollTop > 0 || el.scrollLeft > 0) {
    cancelViewportRestore();
    snapshotViewport();
    return;
  }
  // 打开/保存后库会把滚动清 0；医生已经离开过首行则只抢回滚动，绝不抢光标
  if (lastUserScroll.top > 0 || lastUserScroll.left > 0) {
    restoreScrollPosition(
      {
        left: lastUserScroll.left,
        top: lastUserScroll.top,
        range: rememberedViewport.range,
      },
      { restoreCursor: false },
    );
  }
}

function captureScrollPosition(): CanvasViewport {
  snapshotViewport();
  return {
    left: rememberedViewport.left,
    top: rememberedViewport.top,
    range: rememberedViewport.range,
  };
}

type RestoreViewportOptions = {
  /**
   * 是否还原光标/选区。
   * 默认 false：保存、套模板、滚动抖动等只还原滚动，避免打断正常书写。
   * 仅刷新恢复 / 切 Tab remount 等显式场景传 true。
   */
  restoreCursor?: boolean;
};

function restoreScrollPosition(
  pos?: CanvasViewport | null,
  options?: RestoreViewportOptions,
) {
  const restoreCursor = options?.restoreCursor === true;
  const target = pos ?? rememberedViewport;
  if (!isMeaningfulViewport(target)) {
    cancelViewportRestore();
    rememberedViewport = {
      left: 0,
      top: 0,
      range: target?.range ?? null,
    };
    return;
  }
  rememberedViewport = {
    left: target.left,
    top: target.top,
    range: target.range ?? null,
  };
  const hasScroll = target.top > 0 || target.left > 0;
  const range = target.range;
  const hasRange =
    Boolean(range) && range!.startIndex >= 0 && range!.endIndex >= 0;
  const token = ++restoreToken;
  let cursorApplied = false;
  const apply = (allowCursor: boolean) => {
    if (token !== restoreToken) return;
    const el = hostRef.value;
    if (hasScroll && el) {
      restoringViewport = true;
      el.scrollTop = target.top;
      el.scrollLeft = target.left;
      window.requestAnimationFrame(() => {
        restoringViewport = false;
      });
    }
    // 光标只抢一次；用户正在写则整段跳过（含 restoreCursor:true / 定时探针）
    if (
      allowCursor &&
      restoreCursor &&
      !cursorApplied &&
      hasRange &&
      command.value &&
      range
    ) {
      if (isUserActivelyEditing()) {
        return;
      }
      try {
        if (range.zone != null) {
          command.value.executeSetZone(range.zone);
        }
        command.value.executeFocus({ range });
        cursorApplied = true;
      } catch {
        // 内容变更后选区可能失效，忽略
      }
    }
  };
  for (const t of viewportRestoreTimers) window.clearTimeout(t);
  viewportRestoreTimers = [];
  apply(true);
  void nextTick(() => apply(false));
  requestAnimationFrame(() => {
    apply(false);
    viewportRestoreTimers.push(window.setTimeout(() => apply(false), 80));
    viewportRestoreTimers.push(window.setTimeout(() => apply(false), 200));
  });
}

function holdViewport(): CanvasViewport {
  const viewport = captureScrollPosition();
  viewportHoldCount += 1;
  return viewport;
}

function releaseViewport(pos?: CanvasViewport | null) {
  viewportHoldCount = Math.max(0, viewportHoldCount - 1);
  const target = isMeaningfulViewport(pos)
    ? pos
    : isMeaningfulViewport({
          left: lastUserScroll.left,
          top: lastUserScroll.top,
          range: rememberedViewport.range,
        })
      ? {
          left: lastUserScroll.left,
          top: lastUserScroll.top,
          range: rememberedViewport.range,
        }
      : null;
  if (target) restoreScrollPosition(target);
}

/** 新开另一份病历：从首行开始，不再沿用上一份的滚动 */
function resetViewport() {
  lastUserScroll = { left: 0, top: 0 };
  rememberedViewport = { left: 0, top: 0, range: null };
  cancelViewportRestore();
  const el = hostRef.value;
  if (el) {
    restoringViewport = true;
    el.scrollTop = 0;
    el.scrollLeft = 0;
    window.requestAnimationFrame(() => {
      restoringViewport = false;
    });
  }
}

const applyingExternal = ref(false);
/** 程序写纸后仍可能迟到 contentChange，这段时间内不向外标脏 */
let ignoreUserChangeUntil = 0;
/** 仅吞程序写纸的尾巴；用户已动手时不计入 */
let ignoreChangeBursts = 0;
/** 用户已打字/粘贴/插入：程序写纸窗口立刻失效，真改必须发出 change */
let userContentEditIntent = false;

/** 开始程序写纸：挡 contentChange，避免打开/带入被当成用户改稿 */
function beginExternalWrite(holdMs = 480) {
  applyingExternal.value = true;
  if (userContentEditIntent) return;
  ignoreChangeBursts = 4;
  ignoreUserChangeUntil = Date.now() + holdMs;
}

/** 结束程序写纸：双 rAF 后再放开，压过引擎异步绘制 */
function endExternalWrite() {
  requestAnimationFrame(() => {
    requestAnimationFrame(() => {
      applyingExternal.value = false;
    });
  });
}

/** 程序写纸或冷却期内不向宿主发 change；用户已动手则一律放行 */
function shouldEmitContentChange(): boolean {
  if (userContentEditIntent) return true;
  if (applyingExternal.value) return false;
  if (Date.now() < ignoreUserChangeUntil) return false;
  if (ignoreChangeBursts > 0) {
    ignoreChangeBursts -= 1;
    return false;
  }
  return true;
}

/** 套模板/打开病历：整页替换，不重建实例 */
function setData(data: IEditorData) {
  const instance = editorRef.value;
  if (!instance) return;
  const viewport = captureScrollPosition();
  userContentEditIntent = false;
  beginExternalWrite();
  instance.command.executeSetValue(dataForEditor(data), { isSetCursor: false });
  const finish = () => {
    endExternalWrite();
    if (isMeaningfulViewport(viewport)) {
      restoreScrollPosition(viewport);
    }
  };
  if (props.autoApplyMetadata) {
    requestAnimationFrame(() => {
      applyDemoMetadata();
      requestAnimationFrame(finish);
    });
    return;
  }
  requestAnimationFrame(finish);
}

function zoneText(zone: EditorZone) {
  if (zone === EditorZone.HEADER) return '页眉';
  if (zone === EditorZone.FOOTER) return '页脚';
  return '正文';
}

function applyPaper(label: string) {
  const hit = PAPER_SIZE_OPTIONS.find((item) => item.label === label);
  if (!hit || !command.value) return;
  command.value.executePaperSize(hit.width, hit.height);
  paperLabel.value = hit.label;
}

function applyPaperDirection(dir: PaperDirection) {
  command.value?.executePaperDirection(dir);
  paperDirection.value = dir;
}

function applyPageMode(mode: PageMode) {
  command.value?.executePageMode(mode);
  pageMode.value = mode;
}

function applyEditorMode(mode: EditorMode) {
  command.value?.executeMode(mode);
  editorMode.value = mode;
}

function paperLabelOf(width: number, height: number) {
  const hit = PAPER_SIZE_OPTIONS.find(
    (item) =>
      (item.width === width && item.height === height) ||
      (item.width === height && item.height === width),
  );
  return hit?.label ?? `${width}×${height}`;
}

async function refreshWordCount() {
  const count = await editorRef.value?.command.getWordCount();
  wordCount.value = Number(count ?? 0);
}

let wordCountTimer = 0;

/** 字数统计会把整篇正文交给 worker，页数多时不能每个字都做。 */
function scheduleWordCount() {
  window.clearTimeout(wordCountTimer);
  wordCountTimer = window.setTimeout(() => {
    wordCountTimer = 0;
    void refreshWordCount();
  }, 500);
}

function refreshCursor() {
  const pos = editorRef.value?.command.getCursorPosition();
  cursorRow.value = (pos?.rowNo ?? 0) + 1;
  cursorCol.value = (pos?.index ?? 0) + 1;
}

/** Word 习惯：Ctrl+F 查找，Ctrl+H 替换；在 shell 捕获以免浏览器抢走 */
function openFindReplace(tab: FindReplaceTab) {
  findTab.value = tab;
  showFind.value = true;
  findOpenSession.value += 1;
}

/** 是否快捷插入触发键：F2（单手，无修饰键） */
function isMetadataQuickInsertHotkey(evt: KeyboardEvent): boolean {
  if (evt.ctrlKey || evt.metaKey || evt.altKey || evt.shiftKey) return false;
  return evt.key === 'F2' || evt.code === 'F2';
}

/** 估算快捷插入浮层锚点：优先光标 rangeRects，否则编辑器宿主左上 */
function resolveMetadataQuickInsertAnchor(): { left: number; top: number } {
  const hostBox = hostRef.value?.getBoundingClientRect();
  const fallback = {
    left: (hostBox?.left ?? 120) + 24,
    top: (hostBox?.top ?? 72) + 48,
  };
  try {
    const ctx = command.value?.getRangeContext?.();
    const rects = ctx?.rangeRects;
    const last = rects?.length ? rects[rects.length - 1] : null;
    if (!last || !hostRef.value) return fallback;
    const pageNo = ctx?.endPageNo ?? 0;
    const canvas = hostRef.value.querySelector<HTMLCanvasElement>(
      `canvas[data-index="${pageNo}"]`,
    );
    const canvasBox = canvas?.getBoundingClientRect();
    if (!canvasBox) return fallback;
    return {
      left: canvasBox.left + last.x,
      top: canvasBox.top + last.y + last.height + 6,
    };
  } catch {
    return fallback;
  }
}

/** 打开元数据快捷插入：预填光标前文本，冻结选区供插入回焦 */
function openMetadataQuickInsert() {
  if (!props.enableMetadataQuickInsert || props.readOnly || !command.value) return;
  if (showMetaQuickInsert.value) {
    metaQuickOpenSession.value += 1;
    return;
  }
  if (isCursorInsideControl()) {
    ElMessage.warning('元数据内部不允许再插入元数据');
    return;
  }
  metaQuickInsertRange = captureCanvasInsertRange(command.value);
  metaQuickSeed.value = extractMetadataPrefillKeyword(command.value);
  metaQuickAnchor.value = resolveMetadataQuickInsertAnchor();
  metaQuickOpenSession.value += 1;
  showMetaQuickInsert.value = true;
  // 冻结 range 已拍好：blur 放开 agent，避免方向键/回车仍进画布
  command.value.executeHideCursor?.();
  command.value.executeBlur?.();
}

/** 快捷插入选中：回焦冻结选区后走统一 insertMetaField */
function onMetadataQuickInsertSelect(field: EmrMetadataField) {
  const range = metaQuickInsertRange;
  metaQuickInsertRange = null;
  if (command.value && isValidCanvasRange(range)) {
    if (range.zone != null) {
      command.value.executeSetZone(range.zone);
    }
    command.value.executeFocus({ range });
  }
  void insertMetaField(field);
}

/** Esc/点外关闭：把焦点还回纸面冻结落点 */
function restoreFocusAfterMetaQuickInsertClose() {
  const range = metaQuickInsertRange;
  metaQuickInsertRange = null;
  if (!command.value || !isValidCanvasRange(range)) return;
  if (range.zone != null) {
    command.value.executeSetZone(range.zone);
  }
  command.value.executeFocus({ range });
}

watch(showMetaQuickInsert, (open, wasOpen) => {
  if (!open && wasOpen) {
    restoreFocusAfterMetaQuickInsertClose();
  }
});

/** 标记下一次粘贴走库「保留源格式」；800ms 内没贴上则作废 */
function markKeepSourcePaste() {
  pasteKeepSourceOnce = true;
  window.clearTimeout(pasteKeepSourceTimer);
  pasteKeepSourceTimer = window.setTimeout(() => {
    pasteKeepSourceOnce = false;
  }, 800);
}

/** 吃掉「保留源格式」一次性开关 */
function consumeKeepSourcePaste(): boolean {
  if (!pasteKeepSourceOnce) return false;
  pasteKeepSourceOnce = false;
  window.clearTimeout(pasteKeepSourceTimer);
  return true;
}

/** 光标当前字符格式，给匹配目标格式粘贴用 */
function destStyleFromRange(): CanvasPasteCharStyle {
  const style: CanvasPasteCharStyle = {};
  if (rangeStyle.font) style.font = rangeStyle.font;
  if (rangeStyle.size) style.size = rangeStyle.size;
  if (rangeStyle.bold) style.bold = true;
  if (rangeStyle.italic) style.italic = true;
  if (rangeStyle.underline) style.underline = true;
  if (rangeStyle.strikeout) style.strikeout = true;
  if (rangeStyle.color) style.color = rangeStyle.color;
  return style;
}

function onShellKeydown(evt: KeyboardEvent) {
  if (evt.isComposing) return;
  // 画布按键不一定冒泡到 host，shell capture 用来稳住写稿护栏
  noteUserEdit();

  if (props.enableMetadataQuickInsert && isMetadataQuickInsertHotkey(evt)) {
    evt.preventDefault();
    evt.stopPropagation();
    openMetadataQuickInsert();
    return;
  }

  // Ctrl+Shift+V：先打标，再放行原生 paste，库就能走保留源格式
  if (
    (evt.ctrlKey || evt.metaKey) &&
    evt.shiftKey &&
    !evt.altKey &&
    evt.key.toLowerCase() === 'v'
  ) {
    markKeepSourcePaste();
    return;
  }

  if (!(evt.ctrlKey || evt.metaKey) || evt.altKey || evt.shiftKey) return;
  const key = evt.key.toLowerCase();
  if (key !== 'h' && key !== 'f') return;
  evt.preventDefault();
  evt.stopPropagation();
  openFindReplace(key === 'h' ? 'replace' : 'find');
}

async function refreshCatalog() {
  catalog.value = (await editorRef.value?.command.getCatalog()) ?? [];
}

function jumpCatalog(item: ICatalogItem) {
  editorRef.value?.command.executeLocationCatalog(item.id);
}

function isChoiceHoverTarget(el?: IElement | null) {
  if (!el) return false;
  if (el.controlComponent === 'checkbox' || el.controlComponent === 'radio') return true;
  return el.type === ElementType.CHECKBOX || el.type === ElementType.RADIO;
}

function isFillHoverTarget(el?: IElement | null) {
  if (!el?.controlId || !el.control) return false;
  const type = el.control.type;
  return type === ControlType.TEXT || type === ControlType.NUMBER || type === ControlType.DATE;
}

type EmrFillHitRect = {
  id: string;
  x: number;
  y: number;
  w: number;
  h: number;
  pageNo: number;
};

type EmrDraw = {
  _emrHoverControlId?: string;
  _emrFillHitRects?: EmrFillHitRect[];
  _emrSharpGetDataURL?: boolean;
  hitEmrFillControl?: (draw: EmrDraw, x: number, y: number, pageNo: number) => string;
  render: (o: Record<string, boolean>) => void;
  getPageContainer?: () => HTMLElement;
  isPrintMode?: () => boolean;
  setPagePixelRatio?: (payload: number | null) => void;
  getDataURL?: (payload?: Record<string, unknown>) => Promise<string[]>;
};

/** 1x / 1.25x / 1.5x 屏把纸面提到至少 2 倍像素再缩小，宋体才不发灰 */
function applyEmrCanvasPixelRatio(draw: EmrDraw | null) {
  if (!draw?.setPagePixelRatio) return;
  const dpr = Number(window.devicePixelRatio) || 1;
  draw.setPagePixelRatio(dpr >= 2 ? dpr : 2);
}

/**
 * 库 getDataURL（打印/导出图）会临时把 pagePixelRatio 调到 printPixelRatio，
 * 结束后 setPagePixelRatio(null) 掉回 1x，屏幕字立刻发虚。快照完立刻加回 2 倍。
 */
function bindEmrCanvasPixelRatioAfterSnapshot(draw: EmrDraw | null) {
  if (!draw?.getDataURL || draw._emrSharpGetDataURL) return;
  const original = draw.getDataURL.bind(draw);
  draw.getDataURL = async (payload?: Record<string, unknown>) => {
    try {
      return await original(payload);
    } finally {
      applyEmrCanvasPixelRatio(draw);
    }
  };
  draw._emrSharpGetDataURL = true;
}

function getEditorDraw(): EmrDraw | null {
  const instance = editorRef.value as (Editor & { getDraw?: () => EmrDraw; draw?: EmrDraw }) | null;
  if (typeof instance?.getDraw === 'function') return instance.getDraw();
  return instance?.draw ?? null;
}

type EmrCursorDraw = EmrDraw & {
  isReadonly?: () => boolean;
  getRange?: () => {
    getIsCollapsed: () => boolean;
    getRange: () => { startIndex: number };
  };
  getCursor?: () => { drawCursor: (opt?: Record<string, unknown>) => void };
};

/** 悬停填写槽：写 hoverId 并轻量重绘；补光标必须 isFocus:false，否则会拽回光标页 */
function paintFillControlHover(controlId: string) {
  const draw = getEditorDraw() as EmrCursorDraw | null;
  if (!draw) return;
  if ((draw._emrHoverControlId || '') === controlId) return;
  draw._emrHoverControlId = controlId;
  draw.render({
    isCompute: false,
    isSetCursor: false,
    isSubmitHistory: false,
    isLazy: false,
  });
  try {
    if (draw.isReadonly?.()) return;
    const range = draw.getRange?.();
    if (!range?.getIsCollapsed?.()) return;
    const { startIndex } = range.getRange();
    if (startIndex == null || startIndex < 0) return;
    // 禁止默认 isFocus：库会 moveCursorToVisible，把视口拽回光标所在页
    draw.getCursor?.().drawCursor?.({ isFocus: false });
  } catch {
    /* 悬停补光标失败不影响编辑 */
  }
}

function findPageCanvasFromEvent(evt: MouseEvent): HTMLCanvasElement | null {
  if (evt.target instanceof HTMLCanvasElement && evt.target.dataset.index != null) {
    return evt.target;
  }
  if (typeof evt.composedPath === 'function') {
    for (const node of evt.composedPath()) {
      if (node instanceof HTMLCanvasElement && node.dataset.index != null) {
        return node;
      }
    }
  }
  if (typeof document.elementsFromPoint === 'function') {
    for (const node of document.elementsFromPoint(evt.clientX, evt.clientY)) {
      if (node instanceof HTMLCanvasElement && node.dataset.index != null) {
        return node;
      }
    }
  }
  return null;
}

/** 用绘制时登记的高亮框命中（页眉/表格也能中；不依赖当前 zone）。行缝/容差走 A 层 hitEmrFillControl，禁止再按字循环。 */
function resolveFillHoverIdFromEvent(evt: MouseEvent): string {
  const draw = getEditorDraw();
  if (!draw || draw.isPrintMode?.()) return '';
  const canvas = findPageCanvasFromEvent(evt);
  if (!canvas) return '';
  const rect = canvas.getBoundingClientRect();
  const x = evt.clientX - rect.left;
  const y = evt.clientY - rect.top;
  const pageNo = Number(canvas.dataset.index);
  const hitFn = draw.hitEmrFillControl;
  if (typeof hitFn === 'function') {
    return hitFn(draw, x, y, pageNo) || '';
  }
  const hits = draw._emrFillHitRects;
  if (!hits?.length) return '';
  for (let i = hits.length - 1; i >= 0; i--) {
    const hit = hits[i]!;
    if (hit.pageNo != null && hit.pageNo !== pageNo) continue;
    if (x >= hit.x && x <= hit.x + hit.w && y >= hit.y && y <= hit.y + hit.h) {
      return hit.id || '';
    }
  }
  return '';
}

let fillHoverPageEl: HTMLElement | null = null;
let unbindSeparatorDrag: (() => void) | null = null;

function onFillHoverPageMove(evt: MouseEvent) {
  if (rangeStyle.painter) return;
  paintFillControlHover(resolveFillHoverIdFromEvent(evt));
}

function onFillHoverPageLeave() {
  paintFillControlHover('');
}

function bindFillHoverOnPage(instance: Editor) {
  const draw = (instance as Editor & { getDraw?: () => EmrDraw; draw?: EmrDraw }).getDraw?.()
    ?? (instance as Editor & { draw?: EmrDraw }).draw;
  const page = draw?.getPageContainer?.() ?? hostRef.value?.querySelector('.ce-page-container');
  if (!page) return;
  unbindFillHoverOnPage();
  fillHoverPageEl = page as HTMLElement;
  // capture：光标代理层在 canvas 上方时也能收到
  page.addEventListener('mousemove', onFillHoverPageMove, true);
  page.addEventListener('mouseleave', onFillHoverPageLeave, true);
}

function unbindFillHoverOnPage() {
  if (!fillHoverPageEl) return;
  fillHoverPageEl.removeEventListener('mousemove', onFillHoverPageMove, true);
  fillHoverPageEl.removeEventListener('mouseleave', onFillHoverPageLeave, true);
  fillHoverPageEl = null;
}

function applyCanvasCursor(evt: MouseEvent, cursor: string) {
  const canvas = evt.target;
  if (!(canvas instanceof HTMLCanvasElement)) return;
  if (canvas.style.cursor === 'copy' || canvas.style.cursor === 'col-resize') {
    return;
  }
  if (canvas.style.cursor !== cursor) canvas.style.cursor = cursor;
}

function onChoiceHoverMove(evt: MouseEvent) {
  if (rangeStyle.painter) return;
  if (isSeparatorDragging()) return;
  if (hitSeparator(getEditorDraw(), evt)) {
    applyCanvasCursor(evt, 'row-resize');
    paintFillControlHover('');
    return;
  }
  // isMustDirectHit:false：零宽前后缀/槽间隙也能命中单选等；填写槽改走高亮命中框
  try {
    const hit = command.value?.getPositionContextByEvent(evt, {
      isMustDirectHit: false,
    })?.element;
    applyCanvasCursor(evt, isChoiceHoverTarget(hit) ? 'pointer' : 'text');
  } catch {
    /* 合成 mousemove 或坐标越界时库可能抛，不影响悬停填色 */
  }
  paintFillControlHover(resolveFillHoverIdFromEvent(evt));
}

function onChoiceHoverLeave(evt: MouseEvent) {
  applyCanvasCursor(evt, 'text');
  paintFillControlHover('');
}

function onPositionContextChange(payload: { value?: { isTable?: boolean; tableId?: string } }) {
  const ctx = payload.value;
  activeTableId.value = ctx?.isTable && ctx.tableId ? ctx.tableId : '';
  // 用户挪光标/输入会推送；程序抢焦时 restoringViewport=true，不记成写稿
  if (!restoringViewport) {
    noteUserEdit();
  }
  snapshotViewport();
}

const BORDER_COLOR_PRESETS = [
  { name: '黑色', color: '#000000' },
  { name: '深灰', color: '#333333' },
  { name: '灰色', color: '#666666' },
  { name: '浅灰', color: '#999999' },
] as const;

const BORDER_PT_PRESETS = [0.25, 0.5, 0.75, 1, 1.5, 2.25, 3, 4.5, 6];
/** 透明边框；空串会被库回落到默认黑色 */
const BORDER_COLOR_TRANSPARENT = 'transparent';
const EMR_BORDER_MENU_KEYS = {
  divider: 'emr-table-border-style-divider',
  color: 'emr-table-border-color',
  weight: 'emr-table-border-weight',
} as const;

function borderPtToPx(pt: number): number {
  return Math.round(((pt * 96) / 72) * 100) / 100;
}

function normalizeBorderColor(color: string | undefined): string {
  const value = (color || '#000000').trim().toLowerCase();
  if (!value || value === 'transparent' || value === 'rgba(0,0,0,0)') {
    return BORDER_COLOR_TRANSPARENT;
  }
  return value;
}

function applyContextTableBorder(
  command: Command,
  context: IContextMenuContext,
  patch: { borderColor?: string; borderWidth?: number },
) {
  const id = context.tableElement?.id;
  if (!id) return;
  command.executeUpdateElementById({ id, properties: patch });
}

/** 系统色盘选色；取消返回 null */
function pickNativeColor(initial: string): Promise<string | null> {
  return new Promise((resolve) => {
    const input = document.createElement('input');
    input.type = 'color';
    input.value = /^#[0-9a-fA-F]{6}$/i.test(initial) ? initial : '#000000';
    input.style.cssText =
      'position:fixed;left:0;top:0;width:0;height:0;opacity:0;pointer-events:none;';
    let done = false;
    const finish = (value: string | null) => {
      if (done) return;
      done = true;
      input.remove();
      resolve(value);
    };
    input.addEventListener('change', () => finish(input.value));
    input.addEventListener('cancel', () => finish(null));
    input.addEventListener('blur', () => {
      window.setTimeout(() => finish(null), 300);
    });
    document.body.appendChild(input);
    input.click();
  });
}

function isTableBorderMenuContext(ctx: IContextMenuContext): boolean {
  return !ctx.isReadonly && ctx.isInTable && ctx.options.mode !== EditorMode.FORM;
}

/**
 * 边框颜色 / 磅数提到与「表格边框」同级，避免钻进级联再路过「单元格边框」被挡、被关。
 * 库菜单对象模块级共享，Editor 重建会重复挂载，须先清再插。
 */
function installTableBorderStyleMenu(instance: Editor) {
  const list = instance.register.getContextMenuList();
  const borderMenu = list.find((item) => item.i18nPath === 'contextmenu.table.border');
  // 清掉旧版挂在「表格边框」里的颜色/磅数
  if (borderMenu?.childMenus) {
    borderMenu.childMenus = borderMenu.childMenus.filter((item) => !!item.i18nPath);
  }
  // 清掉历史顶层重复项
  for (let i = list.length - 1; i >= 0; i--) {
    const item = list[i];
    if (
      item?.key === EMR_BORDER_MENU_KEYS.color ||
      item?.key === EMR_BORDER_MENU_KEYS.weight ||
      item?.key === EMR_BORDER_MENU_KEYS.divider ||
      item?.name === '边框颜色' ||
      item?.name === '边框磅数'
    ) {
      list.splice(i, 1);
    }
  }

  const colorMenus: IRegisterContextMenu[] = [
    ...BORDER_COLOR_PRESETS.map((item) => {
      const menu: IRegisterContextMenu = {
        name: item.name,
        when: (ctx) => {
          const current = normalizeBorderColor(ctx.tableElement?.borderColor);
          menu.name = current === item.color ? `${item.name} ✓` : item.name;
          return true;
        },
        callback: (command, ctx) =>
          applyContextTableBorder(command, ctx, { borderColor: item.color }),
      };
      return menu;
    }),
    (() => {
      const menu: IRegisterContextMenu = {
        name: '透明',
        when: (ctx) => {
          const current = normalizeBorderColor(ctx.tableElement?.borderColor);
          menu.name = current === BORDER_COLOR_TRANSPARENT ? '透明 ✓' : '透明';
          return true;
        },
        callback: (command, ctx) =>
          applyContextTableBorder(command, ctx, { borderColor: BORDER_COLOR_TRANSPARENT }),
      };
      return menu;
    })(),
    {
      name: '自定义颜色...',
      when: () => true,
      callback: (command, ctx) => {
        const current = normalizeBorderColor(ctx.tableElement?.borderColor);
        const initial = current === BORDER_COLOR_TRANSPARENT ? '#000000' : current;
        void pickNativeColor(initial).then((color) => {
          if (!color) return;
          applyContextTableBorder(command, ctx, { borderColor: color });
        });
      },
    },
  ];

  const weightMenus: IRegisterContextMenu[] = BORDER_PT_PRESETS.map((pt) => {
    const px = borderPtToPx(pt);
    const menu: IRegisterContextMenu = {
      name: `${pt} 磅`,
      when: (ctx) => {
        const current = ctx.tableElement?.borderWidth ?? 1;
        menu.name = Math.abs(current - px) < 0.04 ? `${pt} 磅 ✓` : `${pt} 磅`;
        return true;
      },
      callback: (command, ctx) => applyContextTableBorder(command, ctx, { borderWidth: px }),
    };
    return menu;
  });

  const extras: IRegisterContextMenu[] = [
    {
      key: EMR_BORDER_MENU_KEYS.color,
      name: '边框颜色',
      when: isTableBorderMenuContext,
      childMenus: colorMenus,
    },
    {
      key: EMR_BORDER_MENU_KEYS.weight,
      name: '边框磅数',
      when: isTableBorderMenuContext,
      childMenus: weightMenus,
    },
  ];
  const borderIndex = list.findIndex((item) => item.i18nPath === 'contextmenu.table.border');
  if (borderIndex >= 0) {
    list.splice(borderIndex + 1, 0, ...extras);
  } else {
    list.push(...extras);
  }
}

function bindListeners(instance: Editor) {
  instance.eventBus.on('mousemove', onChoiceHoverMove);
  instance.eventBus.on('mouseleave', onChoiceHoverLeave);
  instance.eventBus.on('positionContextChange', onPositionContextChange);
  instance.listener.rangeStyleChange = (payload) => {
    Object.assign(rangeStyle, payload);
    refreshCursor();
  };
  instance.listener.visiblePageNoListChange = (pages) => {
    visiblePages.value = pages.map((no) => no + 1).join('、') || '1';
  };
  instance.listener.intersectionPageNoChange = (pageNo) => {
    currentPage.value = pageNo + 1;
  };
  instance.listener.pageSizeChange = (size) => {
    pageCount.value = size;
  };
  instance.listener.pageScaleChange = (scale) => {
    scalePercent.value = Math.round(scale * 100);
  };
  instance.listener.pageModeChange = (mode) => {
    pageMode.value = mode;
  };
  instance.listener.zoneChange = (zone) => {
    zoneLabel.value = zoneText(zone);
  };
  instance.listener.contentChange = () => {
    scheduleWordCount();
    if (showCatalog.value) void refreshCatalog();
    if (shouldEmitContentChange()) {
      emit('change');
    }
  };
}

onMounted(() => {
  const host = hostRef.value;
  if (!host) return;
  const instance = new Editor(host, dataForEditor(props.modelValue), {
    mode: props.readOnly ? EditorMode.READONLY : EditorMode.EDIT,
    locale: 'zhCN',
    // Ctrl+滚轮交给浏览器缩放，不走编辑器纸面缩放
    shortcutDisableKeys: ['pageScale'],
    pageMode: PageMode.PAGING,
    // 官方配置：兼容模式逐字绘制，避免旧浏览器字体度量不一致时把多个字拼在一起画发虚。
    // 字发糊另走 setPagePixelRatio(≥2) + SHARP 补丁钉设备像素，不改字体、不切 SVG。
    renderMode: RenderMode.COMPATIBILITY,
    // 官方 1.1+：行级增量排版（顶层 incrementalCompute，非 lab 子项）
    incrementalCompute: true,
    defaultFont: 'SimSun',
    defaultSize: 16,
    defaultRowMargin: 1.5,
    width: 794,
    height: 1123,
    // Word「窄」页边距 1.27 厘米（96dpi ≈ 48px），上右下左
    margins: [48, 48, 48, 48],
    paperDirection: PaperDirection.VERTICAL,
    pageGap: 16,
    background: { color: '#ffffff' },
    underlineColor: '#b0b8c2',
    zone: { tipDisabled: true },
    ruler: { disabled: true },
    header: { disabled: false, editable: true, top: 28, inactiveAlpha: 1 },
    footer: { disabled: false, editable: true, bottom: 36 },
    table: {
      // 宋体小四单倍一行约 22px。上下留白会把行再撑高，所以垂直内边距为 0，默认行高才能落在 24px。
      tdPadding: [0, 4, 0, 4],
      defaultTrMinHeight: 24,
    },
    pageNumber: {
      disabled: false,
      bottom: 28,
      size: 12,
      color: '#333333',
      format: EMR_CANVAS_PAGE_NUMBER_FORMAT,
    },
    placeholder: {
      data: '请在此处编辑内容',
    },
    control: {
      placeholderColor: FILL_CONTROL_PLACEHOLDER_COLOR,
      // 全局不要括号/蓝底：填写类用零宽边界 + 自身 highlight；单选多选同零宽边界。
      prefix: '',
      postfix: '',
      borderWidth: 0,
      borderColor: '',
      activeBackgroundColor: '',
      disabledBackgroundColor: '',
      existValueBackgroundColor: '',
      noValueBackgroundColor: '',
    },
    checkbox: {
      width: 14,
      height: 14,
      gap: 6,
      lineWidth: 1,
      fillStyle: '#ffffff',
      strokeStyle: '#8a93a0',
    },
    radio: {
      width: 14,
      height: 14,
      gap: 6,
      lineWidth: 1,
      fillStyle: '#5b6b7c',
      strokeStyle: '#8a93a0',
    },
  });
  instance.use(docxPlugin);
  editorRef.value = instance;
  command.value = instance.command;
  const draw = getEditorDraw();
  applyEmrCanvasPixelRatio(draw);
  bindEmrCanvasPixelRatioAfterSnapshot(draw);
  editorMode.value = props.readOnly ? EditorMode.READONLY : EditorMode.EDIT;
  /**
   * 默认匹配当前格式（外系统 HTML 抽纯文本，字号字体跟光标）。
   * 本页复制对得上 ce-clipboard 则放行库（控件/表格不拍扁）。
   * Ctrl+Shift+V / 右键「粘贴并保留源格式」放行库 HTML。
   * 只有图、没有字：放行库贴图。CLIP 补丁仍防 HTTP 下 readText 崩。
   */
  ensureEmrPasteCache();
  host.addEventListener('contextmenu', onEditorContextMenuCapture, true);
  instance.override.paste = (evt?: ClipboardEvent) => {
    if (props.readOnly) return;
    if (consumeKeepSourcePaste() || evt?.shiftKey) {
      return { preventDefault: false };
    }
    if (evt?.clipboardData && clipboardLooksLikeImagePaste(evt.clipboardData)) {
      return { preventDefault: false };
    }
    const live = captureCanvasInsertRange(instance.command);
    const range =
      live && live.startIndex !== -1 && live.endIndex !== -1 ? live : contextMenuRange;
    if (evt?.clipboardData) {
      const text = clipboardDataToPlainText(evt.clipboardData);
      if (text && isCanvasEditorInternalClipboard(text)) {
        return { preventDefault: false };
      }
      if (text) {
        markUserContentEditIntent();
        insertCanvasImportText({
          command: instance.command,
          text,
          range,
          style: destStyleFromRange(),
        });
        return;
      }
      return { preventDefault: false };
    }
    const clipboardProbe = resolveEmrPastePayload();
    void (async () => {
      const text = pastePayloadToPlainText(await clipboardProbe);
      if (text && isCanvasEditorInternalClipboard(text)) {
        pasteKeepSourceOnce = true;
        instance.command.executePaste();
        return;
      }
      if (text) {
        markUserContentEditIntent();
        insertCanvasImportText({
          command: instance.command,
          text,
          range,
          style: destStyleFromRange(),
        });
        return;
      }
      if (tryNativePasteOnAgent(host)) return;
      ElMessage.warning(
        canUseClipboardReadApi()
          ? '无法读取剪贴板，请用 Ctrl+V 粘贴，或在地址栏允许剪贴板权限'
          : '病历编辑器右键无法读取系统剪贴板，请使用 Ctrl+V 粘贴',
      );
    })();
  };
  /**
   * 元数据侧栏拖入：库在 dragover 已把光标移到指针下，drop 时按 MIME 插控件。
   * 非本侧栏拖入放行库默认（纯文本 / 图片）。
   */
  instance.override.drop = (evt: DragEvent) => {
    const payload = parseEmrMetaDragPayload(evt);
    if (!payload) {
      return { preventDefault: false };
    }
    if (props.readOnly) {
      return;
    }
    void insertMetaField({
      fieldKey: payload.fieldKey,
      label: payload.label,
      group: '',
      editable: payload.editable,
      required: payload.required === true,
      allowDelete: payload.allowDelete !== false,
      controlType: payload.controlType,
      formatPattern: payload.formatPattern,
      options: payload.options,
    });
  };
  bindListeners(instance);
  bindFillHoverOnPage(instance);
  unbindSeparatorDrag?.();
  unbindSeparatorDrag = bindSeparatorDrag({
    getDraw: getEditorDraw,
    getCommand: () => command.value,
    isReadonly: () => props.readOnly,
    onEdit: markUserContentEditIntent,
  });
  installTableBorderStyleMenu(instance);
  installMetaChoiceDisplayMenu(instance);
  installPasteKeepSourceMenu(instance);
  const options = instance.command.getOptions();
  // 热更新色值后，已创建实例也写回占位色并轻量重绘
  if (options.control) {
    options.control.placeholderColor = FILL_CONTROL_PLACEHOLDER_COLOR;
  }
  paperLabel.value = paperLabelOf(options.width, options.height);
  paperDirection.value = options.paperDirection;
  void refreshWordCount();
  host.addEventListener('scroll', onHostScroll, { passive: true });
  host.addEventListener('wheel', markUserScrollIntent, { passive: true });
  host.addEventListener('pointerdown', onHostPointerDown, { passive: true });
  host.addEventListener('touchstart', onHostPointerDown, { passive: true });
  host.addEventListener('keydown', markUserEditIntent, true);
  host.addEventListener('paste', markUserContentEditIntent, true);
  host.addEventListener('compositionend', markUserContentEditIntent, true);
  window.addEventListener('pointerup', onHostPointerRelease, { passive: true });
  window.addEventListener('pointercancel', onHostPointerRelease, { passive: true });
  userContentEditIntent = false;
  beginExternalWrite(640);
  if (props.autoApplyMetadata) {
    // 下一帧再写：等控件树就绪后再按 conceptId 带入
    requestAnimationFrame(() => applyDemoMetadata());
  }
  // 写病历：强制重拉目录后再回填必填点。模版工作台（autoApplyMetadata=false）只拉目录，
  // 禁止再整页 executeSetValue——会与外部 setData 灌大模板抢主线程，表现为一直转圈。
  void loadMetadataCatalog(true).then(() => {
    if (!props.autoApplyMetadata) {
      endExternalWrite();
      return;
    }
    const ed = editorRef.value;
    if (!ed) {
      endExternalWrite();
      return;
    }
    beginExternalWrite(640);
    ed.command.executeSetValue(dataForEditor(getData()), { isSetCursor: false });
    requestAnimationFrame(() => endExternalWrite());
  });
});

onActivated(() => {
  // KeepAlive 回来只补滚动；光标由 medical-record-form 显式 restoreCursor 负责
  restoreScrollPosition(rememberedViewport, { restoreCursor: false });
});

onDeactivated(() => {
  snapshotViewport();
});

/** 查看模板切只读，编辑模板切可写 */
watch(
  () => props.readOnly,
  (readonly) => {
    applyEditorMode(readonly ? EditorMode.READONLY : EditorMode.EDIT);
  },
);

onBeforeUnmount(() => {
  window.clearTimeout(wordCountTimer);
  window.clearTimeout(pasteKeepSourceTimer);
  pasteKeepSourceOnce = false;
  for (const t of viewportRestoreTimers) window.clearTimeout(t);
  viewportRestoreTimers = [];
  unbindFillHoverOnPage();
  unbindSeparatorDrag?.();
  unbindSeparatorDrag = null;
  hostRef.value?.removeEventListener('scroll', onHostScroll);
  hostRef.value?.removeEventListener('wheel', markUserScrollIntent);
  hostRef.value?.removeEventListener('pointerdown', onHostPointerDown);
  hostRef.value?.removeEventListener('touchstart', onHostPointerDown);
  hostRef.value?.removeEventListener('keydown', markUserEditIntent, true);
  hostRef.value?.removeEventListener('paste', markUserContentEditIntent, true);
  hostRef.value?.removeEventListener('compositionend', markUserContentEditIntent, true);
  window.removeEventListener('pointerup', onHostPointerRelease);
  window.removeEventListener('pointercancel', onHostPointerRelease);
  hostRef.value?.removeEventListener('contextmenu', onEditorContextMenuCapture, true);
  editorRef.value?.eventBus.off('mousemove', onChoiceHoverMove);
  editorRef.value?.eventBus.off('mouseleave', onChoiceHoverLeave);
  editorRef.value?.eventBus.off('positionContextChange', onPositionContextChange);
  editorRef.value?.destroy();
  editorRef.value = null;
  command.value = null;
  contextMenuRange = null;
});

/** 按 conceptId 带入当前 metadataValues */
function applyDemoMetadata() {
  return applyHostMetadata(props.metadataValues, props.autoApplyOverwrite);
}

/** 宿主写入指定字段；overwrite=false 只填空槽 */
function applyHostMetadata(values: Record<string, string>, overwrite = true) {
  const viewport = captureScrollPosition();
  beginExternalWrite();
  const n = applyMetadataValues(command.value, values, { overwrite });
  if (n > 0) void refreshWordCount();
  requestAnimationFrame(() => {
    endExternalWrite();
    if (isMeaningfulViewport(viewport)) {
      restoreScrollPosition(viewport);
    }
  });
  return n;
}

/**
 * 光标/选区是否落在控件内部。
 * 注意：getRangeContext 的 Sn 只带出 control / controlComponent，不带 controlId，
 * 不能靠 controlId 判断（会永远为 false）。
 * 后缀边界上视为控件外，允许在其后插入。
 */
function isCursorInsideControl(): boolean {
  const ctx = command.value?.getRangeContext();
  if (!ctx) return false;
  const start = ctx.startElement;
  const end = ctx.endElement;
  if (end?.controlComponent === ControlComponent.POSTFIX) return false;
  // 前缀 / 占位 / 值 / 选项等任一控件组件，或带 control 定义，即视为控件内
  return !!(
    start?.control ||
    end?.control ||
    (start?.controlComponent && start.controlComponent !== ControlComponent.POSTFIX) ||
    (end?.controlComponent && end.controlComponent !== ControlComponent.POSTFIX)
  );
}

/** 光标是否在带 conceptId 的选项类元数据控件内（下拉 / 方块） */
function isMetaChoiceControlContext(ctx: IContextMenuContext): boolean {
  if (ctx.isReadonly || props.readOnly) return false;
  const control = ctx.startElement?.control ?? ctx.endElement?.control;
  if (!control?.conceptId) return false;
  return control.type === ControlType.SELECT || control.type === ControlType.CHECKBOX;
}

/** 从已落纸控件还原定义层 controlType（单选 / 多选） */
function resolveMetaControlTypeFromElement(control: NonNullable<IElement['control']>): string {
  if (control.isMultiSelect === true) return 'multi_select';
  if (control.type === ControlType.CHECKBOX && control.max !== 1) return 'multi_select';
  return 'select';
}

/** 纸面右键：切换选项类元数据的下拉 / 复选框展示 */
function replaceMetaChoiceDisplay(
  cmd: Command,
  ctx: IContextMenuContext,
  display: 'select' | 'checkbox',
) {
  const el = ctx.startElement ?? ctx.endElement;
  const control = el?.control;
  if (!control?.conceptId) return;
  const current: 'select' | 'checkbox' =
    control.type === ControlType.CHECKBOX ? 'checkbox' : 'select';
  if (current === display) return;

  const fieldKey = String(control.conceptId);
  const label = String(control.placeholder ?? fieldKey).trim() || fieldKey;
  // 模版设计改展示时保持可操作；医生站才跟当前 disabled
  const editable =
    props.enforceMetadataRuntimeLocks !== true ? true : control.disabled !== true;
  const options = (control.valueSets ?? [])
    .map((item) => {
      const code = String(item.code ?? '').trim();
      const text = String(item.value ?? '').trim();
      if (!code && !text) return null;
      return { code: code || text, label: text || code };
    })
    .filter((item): item is { code: string; label: string } => item != null);

  const next = meta(fieldKey, label, editable, {
    controlType: resolveMetaControlTypeFromElement(control),
    options,
    choiceDisplay: display,
    required: control.required === true,
  });

  /**
   * 禁止 executeRemoveControl({ id })：该路径不回写光标，随后 insertControl
   * 会因选区仍落在旧控件/越界而静默 return，元数据整块消失。
   * 先 location 到控件 → 无参按选区删除（库会 setRange 到删后落点）→ 再插入。
   */
  const controlId = el?.controlId;
  // 切换非左键触发：patch 下 SELECT 不会 awake
  window.__EMR_LAST_POINTER_BUTTON__ = 2;
  if (controlId) {
    cmd.executeLocationControl(controlId);
  } else if (contextMenuRange && contextMenuRange.startIndex !== -1) {
    cmd.executeFocus({ range: contextMenuRange });
  }
  cmd.executeRemoveControl();
  let afterRemove = captureCanvasInsertRange(cmd);
  if (!afterRemove && contextMenuRange && contextMenuRange.startIndex !== -1) {
    const at = Math.max(0, contextMenuRange.startIndex - 1);
    cmd.executeSetRange(at, at);
    afterRemove = captureCanvasInsertRange(cmd);
  }
  if (!afterRemove) {
    ElMessage.warning('切换展示失败，请再试一次');
    window.__EMR_LAST_POINTER_BUTTON__ = 0;
    return;
  }
  cmd.executeInsertControl(next);
  window.__EMR_LAST_POINTER_BUTTON__ = 0;
}

/** 纸面右键在「粘贴」下增加「粘贴并保留源格式」 */
function installPasteKeepSourceMenu(instance: Editor) {
  const list = instance.register.getContextMenuList();
  for (let i = list.length - 1; i >= 0; i--) {
    if (list[i]?.key === EMR_PASTE_KEEP_SOURCE_KEY) {
      list.splice(i, 1);
    }
  }
  const pasteIndex = list.findIndex((item) => item.i18nPath === 'contextmenu.global.paste');
  const isMac = typeof navigator !== 'undefined' && /Mac OS X/.test(navigator.userAgent);
  const item: IRegisterContextMenu = {
    key: EMR_PASTE_KEEP_SOURCE_KEY,
    name: '粘贴并保留源格式',
    shortCut: `${isMac ? '⌘' : 'Ctrl'} + Shift + V`,
    when: (ctx) => !ctx.isReadonly && ctx.editorTextFocus,
    callback: (cmd) => {
      markKeepSourcePaste();
      cmd.executePaste();
    },
  };
  if (pasteIndex >= 0) {
    list.splice(pasteIndex + 1, 0, item);
  } else {
    list.push(item);
  }
}

/** 纸面右键：选项类元数据可改展示方式（插入默认下拉，不再弹窗） */
function installMetaChoiceDisplayMenu(instance: Editor) {
  const list = instance.register.getContextMenuList();
  for (let i = list.length - 1; i >= 0; i--) {
    if (list[i]?.key === EMR_META_CHOICE_MENU_KEY) {
      list.splice(i, 1);
    }
  }
  list.push({
    key: EMR_META_CHOICE_MENU_KEY,
    name: '展示方式',
    when: isMetaChoiceControlContext,
    childMenus: [
      {
        name: '下拉选择',
        when: () => true,
        callback: (cmd, ctx) => replaceMetaChoiceDisplay(cmd, ctx, 'select'),
      },
      {
        name: '复选框（方块）',
        when: () => true,
        callback: (cmd, ctx) => replaceMetaChoiceDisplay(cmd, ctx, 'checkbox'),
      },
    ],
  });
}

/** 侧栏点选/拖入/F2：插入元数据槽；选项类默认下拉，右键可指定展示；控件内禁止嵌套 */
function insertMetaField(
  field: EmrMetadataField,
  choiceDisplay?: 'select' | 'checkbox',
) {
  if (isCursorInsideControl()) {
    ElMessage.warning('元数据内部不允许再插入元数据');
    return;
  }
  markUserContentEditIntent();
  // 选项类默认下拉；侧栏右键可显式指定复选框
  const display = isMetaChoiceField(field) ? (choiceDisplay ?? 'select') : undefined;
  // 模版设计：槽一律可操作；写病历才按目录 editable 回填 disabled
  const editableInDesigner = props.enforceMetadataRuntimeLocks !== true;
  command.value?.executeInsertControl(
    meta(
      field.fieldKey,
      field.label,
      editableInDesigner ? true : field.editable === true,
      {
        controlType: field.controlType,
        formatPattern: field.formatPattern,
        options: field.options,
        choiceDisplay: display,
        required: field.required === true,
      },
    ),
  );
}

/** 快照选区（插入诊断/医嘱弹窗前） */
function captureInsertRange() {
  return captureCanvasInsertRange(command.value);
}

/** 在光标/冻结选区插入诊断、医嘱纯文本 */
function insertPlainText(text: string, range?: ReturnType<typeof captureCanvasInsertRange>) {
  markUserContentEditIntent();
  const ok = insertCanvasImportText({
    command: command.value,
    text,
    range,
    style: destStyleFromRange(),
  });
  if (ok) {
    void refreshWordCount();
    emit('change');
  }
  return ok;
}

/** Canvas 编辑器打印：渲染纸面后打开浏览器打印 */
async function printDocument() {
  if (!command.value) return;
  await command.value.executePrint();
}

defineExpose({
  getData,
  setData,
  hasUserEdited,
  applyMetadata: applyDemoMetadata,
  applyHostMetadata,
  captureInsertRange,
  insertPlainText,
  insertMetaField,
  printDocument,
  captureScrollPosition,
  restoreScrollPosition,
  holdViewport,
  releaseViewport,
  resetViewport,
  /** 压测探针：滚动容器 */
  getHost: () => hostRef.value,
  /** 压测探针：画布实例（含 getDraw） */
  getEditor: () => editorRef.value,
});
</script>

<template>
  <div class="canvas-emr-shell" @keydown.capture="onShellKeydown">
    <CanvasWordToolbar
      :command="command"
      :range-style="rangeStyle"
      :table-id="activeTableId"
      :station-position="stationPosition"
      @user-edit="markUserContentEditIntent"
      @toggle-find="showFind ? (showFind = false) : openFindReplace('replace')"
      @toggle-catalog="
        showCatalog = !showCatalog;
        if (showCatalog) void refreshCatalog();
      "
    >
      <template v-if="$slots.print" #print>
        <slot name="print" />
      </template>
      <template v-if="$slots.host" #host>
        <slot name="host" />
      </template>
    </CanvasWordToolbar>
    <div class="canvas-emr-shell__body">
      <MetadataSidebar
        v-if="showMetadataSidebar"
        :can-apply="Boolean(command)"
        :show-apply="showApplyPatient"
        @insert="(field, choiceDisplay) => insertMetaField(field, choiceDisplay)"
        @apply="applyDemoMetadata"
      />
      <aside v-if="showCatalog" class="catalog-pane">
        <div class="catalog-pane__title">目录</div>
        <el-empty v-if="!catalog.length" description="插入标题后生成目录" :image-size="48" />
        <ul v-else class="catalog-tree">
          <li v-for="item in catalog" :key="item.id">
            <button type="button" class="catalog-tree__item" @click="jumpCatalog(item)">
              {{ item.name }}
            </button>
            <ul v-if="item.subCatalog?.length">
              <li v-for="child in item.subCatalog" :key="child.id">
                <button type="button" class="catalog-tree__item" @click="jumpCatalog(child)">
                  {{ child.name }}
                </button>
              </li>
            </ul>
          </li>
        </ul>
      </aside>
      <div ref="hostRef" class="canvas-emr-editor" />
    </div>
    <FindReplaceDialog
      v-model="showFind"
      v-model:tab="findTab"
      :command="command"
      :open-session="findOpenSession"
    />
    <MetadataQuickInsertPopover
      v-model="showMetaQuickInsert"
      :command="command"
      :open-session="metaQuickOpenSession"
      :seed-keyword="metaQuickSeed"
      :anchor-left="metaQuickAnchor.left"
      :anchor-top="metaQuickAnchor.top"
      @select="onMetadataQuickInsertSelect"
    />
    <div class="canvas-emr-status office-status">
      <span>可见页：{{ visiblePages }}</span>
      <span>页面：{{ currentPage }}/{{ pageCount }}</span>
      <span>字数：{{ wordCount }}</span>
      <span>行：{{ cursorRow }}</span>
      <span>列：{{ cursorCol }}</span>
      <span>区域：{{ zoneLabel }}</span>
      <el-select :model-value="paperLabel" size="small" style="width: 100px" @change="applyPaper">
        <el-option
          v-for="item in PAPER_SIZE_OPTIONS"
          :key="item.label"
          :label="item.label"
          :value="item.label"
        />
      </el-select>
      <el-select
        :model-value="paperDirection"
        size="small"
        style="width: 88px"
        @change="applyPaperDirection"
      >
        <el-option
          v-for="item in PAPER_DIRECTION_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-select :model-value="pageMode" size="small" style="width: 88px" @change="applyPageMode">
        <el-option
          v-for="item in PAGE_MODE_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-select
        :model-value="editorMode"
        size="small"
        style="width: 108px"
        @change="applyEditorMode"
      >
        <el-option
          v-for="item in EDITOR_MODE_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button-group>
        <el-button size="small" @click="command?.executePageScaleMinus()">-</el-button>
        <el-button size="small" @click="command?.executePageScaleRecovery()"
          >{{ scalePercent }}%</el-button
        >
        <el-button size="small" @click="command?.executePageScaleAdd()">+</el-button>
      </el-button-group>
      <div v-if="$slots['status-actions']" class="canvas-emr-status__actions">
        <slot name="status-actions" />
      </div>
    </div>
  </div>
</template>
