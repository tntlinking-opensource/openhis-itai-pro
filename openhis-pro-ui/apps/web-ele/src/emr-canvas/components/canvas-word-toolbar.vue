<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';

import {
  ControlType,
  EDITOR_COMPONENT,
  EditorComponent,
  EditorZone,
  ElementType,
  ListStyle,
  ListType,
  RowFlex,
  SurroundPosition,
  TitleLevel,
  type Command,
  type IElement,
  type IRangeStyle,
} from '@hufe921/canvas-editor';
/** 挂上 executeExportDocx 类型（插件在 CanvasEmrEditor 里注册） */
import type { IExportDocxOption } from '@hufe921/canvas-editor-plugin-docx';

import InsertWidgetDialog, {
  type InsertWidgetKind,
  type InsertWidgetResult,
} from '#/emr-canvas/components/InsertWidgetDialog.vue';
import RibbonBtn from '#/emr-canvas/components/word-ribbon/RibbonBtn.vue';
import RibSvg from '#/emr-canvas/components/word-ribbon/RibSvg.vue';
import WordColorPanel from '#/emr-canvas/components/word-ribbon/WordColorPanel.vue';
import {
  FONT_OPTIONS,
  FONT_SIZE_OPTIONS,
  LINE_SPACING_PRESETS,
  LIST_OPTIONS,
  MARGIN_PRESETS,
  STYLE_GALLERY,
} from '#/emr-canvas/constants/word-ribbon';
/** 外挂样式：院点 override 生产包 scoped 会丢，ribbon 用相对路径 css */
import '../styles/office-ribbon.css';
import './canvas-word-toolbar.css';
import { TABLE_ROW_HEIGHT_40PT } from '#/emr-canvas/templates/canvas-kit';
import { buildControlElement } from '#/emr-canvas/utils/canvas-controls';
import {
  SEPARATOR_GAP_STEP,
  activeZoneList,
  clampSeparatorGap,
  findSeparatorIndex,
  findSeparatorIndexFallback,
  nudgeSeparatorList,
  tightenSeparatorAbove,
  zoneWritePayload,
} from '#/emr-canvas/utils/separator-layout';

defineOptions({ name: 'CanvasWordToolbar' });

const props = defineProps<{
  command: Command | null;
  rangeStyle: IRangeStyle;
  /** 光标所在表格；空表示不在表格里 */
  tableId?: string;
  /** 站内操作列（全屏/保存等）位置：默认右侧，门诊可置左 */
  stationPosition?: 'start' | 'end';
}>();

const emit = defineEmits<{
  toggleCatalog: [];
  toggleFind: [];
  /** 工具条真正改了纸面（加粗/字号等），宿主用来标脏 */
  userEdit: [];
}>();

const tableHover = reactive({ row: 3, col: 3 });
/** Word 常用边框磅值。库默认 1px，约 0.75 磅 */
const BORDER_PT_PRESETS = [0.25, 0.5, 0.75, 1, 1.5, 2.25, 3, 4.5, 6];
const BORDER_COLOR_TRANSPARENT = 'transparent';
const borderColor = ref('#000000');
const borderTransparent = ref(false);
const borderPt = ref(0.75);
/** 选中行（或当前行）行高，单位磅 */
const rowHeightPt = ref(18);
/** 半份 1.5 倍额外行间；下一行还有上半份，合起来约 15px */
const TABLE_AFTER_GAP_DEFAULT = 8;
/** 表格与下方正文多留的间距（px）；未手改时菜单里按 8 显示 */
const tableAfterPx = ref(TABLE_AFTER_GAP_DEFAULT);
/** 点开表格菜单时记住，避免点颜色框后光标离开表格 */
const latchedTableId = ref('');
const imageInputRef = ref<HTMLInputElement | null>(null);
const widgetOpen = ref(false);
const widgetKind = ref<InsertWidgetKind>('text');
/** Word 字体色 / 高亮色面板显隐 */
const colorPanelOpen = ref(false);
const highlightPanelOpen = ref(false);
/** 「更多颜色」色盘展开时加宽 popover */
const colorMoreOpen = ref(false);
const highlightMoreOpen = ref(false);
/** Word 拆分按钮：记住上次选用色，点主按钮直接复用 */
const lastFontColor = ref('#C00000');
const lastHighlightColor = ref('#FFFF00');

/** 横线：样式 / 粗细 / 颜色（库用 dashArray + lineWidth + color） */
type SeparatorStyleKey = 'solid' | 'dashed' | 'dotted';
const SEPARATOR_STYLES: { key: SeparatorStyleKey; label: string; dash: number[] }[] = [
  { key: 'solid', label: '实线', dash: [] },
  { key: 'dashed', label: '虚线', dash: [6, 4] },
  { key: 'dotted', label: '点线', dash: [1.5, 2] },
];
const SEPARATOR_WIDTH_PRESETS = [0.5, 0.75, 1, 1.15, 1.5, 2, 2.5, 3];
const separatorStyle = ref<SeparatorStyleKey>('solid');
const separatorWidth = ref(1.15);
const separatorColor = ref('#000000');
const separatorHasTarget = ref(false);

const titleValue = computed({
  get: () => props.rangeStyle.level ?? 'body',
  set: (value: TitleLevel | 'body') => {
    props.command?.executeTitle(value === 'body' ? null : value);
  },
});

const align = computed(() => props.rangeStyle.rowFlex);

const lineSpacingLabel = computed(() => {
  const hit = LINE_SPACING_PRESETS.find((item) => item.value === props.rangeStyle.rowMargin);
  return hit?.label ?? '行距';
});

const borderPtOptions = computed(() => {
  const values = new Set(BORDER_PT_PRESETS);
  values.add(borderPt.value);
  return [...values].sort((a, b) => a - b);
});

/** 库里的 borderWidth 是像素；界面按磅 */
function borderPxToPt(px: number): number {
  const pt = (px * 72) / 96;
  const hit = BORDER_PT_PRESETS.find((item) => Math.abs(item - pt) < 0.04);
  return hit ?? Math.round(pt * 100) / 100;
}

function borderPtToPx(pt: number): number {
  return Math.round(((pt * 96) / 72) * 100) / 100;
}

function rememberTable() {
  if (props.tableId) latchedTableId.value = props.tableId;
}

function resolveSelectedTrIndexes(cmd: Command, tableId: string): number[] {
  const range = cmd.getRange();
  if (range?.isCrossRowCol && range.tableId === tableId) {
    const start = Math.min(range.startTrIndex ?? 0, range.endTrIndex ?? 0);
    const end = Math.max(range.startTrIndex ?? 0, range.endTrIndex ?? 0);
    return Array.from({ length: end - start + 1 }, (_, i) => start + i);
  }
  const ctx = cmd.getRangeContext();
  if (ctx?.isTable && ctx.trIndex != null) return [ctx.trIndex];
  return [0];
}

function syncTableBorder() {
  rememberTable();
  const id = latchedTableId.value;
  if (!props.command || !id) return;
  const table = props.command.getElementById({ id }).find((el) => el.type === ElementType.TABLE);
  if (!table) return;
  const color = (table.borderColor || '#000000').trim().toLowerCase();
  borderTransparent.value = color === BORDER_COLOR_TRANSPARENT || color === 'rgba(0,0,0,0)';
  borderColor.value = borderTransparent.value ? '#000000' : table.borderColor || '#000000';
  borderPt.value = borderPxToPt(table.borderWidth ?? 1);
  const indexes = resolveSelectedTrIndexes(props.command, id);
  const sample = table.trList?.[indexes[0] ?? 0];
  rowHeightPt.value = borderPxToPt(sample?.height ?? sample?.minHeight ?? 24);
  tableAfterPx.value =
    typeof table.spacingAfter === 'number'
      ? clampSeparatorGap(table.spacingAfter)
      : TABLE_AFTER_GAP_DEFAULT;
}

function applyTableBorder(patch: { borderColor?: string; borderWidth?: number }) {
  const id = latchedTableId.value;
  if (!id) return;
  run((cmd) => {
    cmd.executeUpdateElementById({ id, properties: patch });
  });
}

function onBorderColor(evt: Event) {
  const color = (evt.target as HTMLInputElement).value;
  if (!color) return;
  borderColor.value = color;
  borderTransparent.value = false;
  applyTableBorder({ borderColor: color });
}

function setBorderTransparent() {
  borderTransparent.value = true;
  applyTableBorder({ borderColor: BORDER_COLOR_TRANSPARENT });
}

function onBorderPt(evt: Event) {
  const pt = Number((evt.target as HTMLSelectElement).value);
  if (!Number.isFinite(pt) || pt <= 0) return;
  borderPt.value = pt;
  applyTableBorder({ borderWidth: borderPtToPx(pt) });
}

function onRowHeightApply() {
  const id = latchedTableId.value;
  const cmd = props.command;
  if (!cmd || !id) return;
  const pt = Number(rowHeightPt.value);
  if (!Number.isFinite(pt) || pt <= 0) return;
  const px = borderPtToPx(pt);
  const table = cmd.getElementById({ id }).find((el) => el.type === ElementType.TABLE);
  if (!table?.trList?.length) return;
  const targets = new Set(resolveSelectedTrIndexes(cmd, id));
  run((c) => {
    c.executeUpdateElementById({
      id,
      properties: {
        trList: (table.trList ?? []).map((tr, index) =>
          targets.has(index) ? { ...tr, height: px, minHeight: px } : tr,
        ),
      },
    });
  });
}

function applyTableAfter(px: number) {
  const id = latchedTableId.value;
  if (!id) return;
  const gap = clampSeparatorGap(px);
  tableAfterPx.value = gap;
  run((cmd) => {
    cmd.executeUpdateElementById({
      id,
      properties: { spacingAfter: gap },
    });
  });
}

function onTableAfterApply() {
  const px = Number(tableAfterPx.value);
  if (!Number.isFinite(px)) return;
  applyTableAfter(px);
}

function nudgeTableAfter(dir: 1 | -1) {
  applyTableAfter(tableAfterPx.value + dir * SEPARATOR_GAP_STEP);
}

watch(
  () => props.tableId,
  (id) => {
    if (id) {
      latchedTableId.value = id;
      syncTableBorder();
    }
  },
);

/** 执行编辑器命令 */
function run(fn: (cmd: Command) => void) {
  if (!props.command) return;
  emit('userEdit');
  fn(props.command);
}

/** 导出当前纸面为 Word（官方 docx 插件） */
async function exportWord() {
  const cmd = props.command;
  if (!cmd?.executeExportDocx) return;
  const stamp = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  const option: IExportDocxOption = {
    fileName: `病历_${stamp.getFullYear()}${pad(stamp.getMonth() + 1)}${pad(stamp.getDate())}_${pad(stamp.getHours())}${pad(stamp.getMinutes())}`,
  };
  await cmd.executeExportDocx(option);
}

/**
 * 点字号下拉时，document mousedown 会先走库的 recoveryRangeStyle，
 * 把指示器重置成 defaultSize（小四），正文其实还是四号。
 * A 层 TABLE_RANGE_STYLE 只管整表选中读格内字号；点工具条下拉仍会被库刷掉，
 * 所以这里冻住回显。两套职责不同，禁止用其中一套顶替另一套。
 */
const frozenStyle = ref<{ font?: string; size?: number } | null>(null);
const holdSizeEcho = ref(false);

type FillControlNode = {
  type?: string;
  conceptId?: string;
  size?: number;
  font?: string;
  value?: IElement[] | null;
};

function visitTextStyle(
  nodes: IElement[] | undefined,
  sizes: Set<number>,
  fonts: Set<string>,
  defaultSize: number,
  defaultFont: string,
) {
  if (!nodes?.length) return;
  for (const node of nodes) {
    if (!node || node.type === ElementType.TABLE) continue;
    const raw = node.value;
    if (raw !== '\u200b' && (raw || node.size || node.font)) {
      sizes.add(node.size || defaultSize);
      fonts.add(node.font || defaultFont);
    }
    const inner = (node.control as FillControlNode | undefined)?.value;
    if (Array.isArray(inner)) visitTextStyle(inner, sizes, fonts, defaultSize, defaultFont);
  }
}

function styleFromNodes(nodes: IElement[] | undefined): { font?: string; size?: number } | null {
  const cmd = props.command;
  if (!cmd || !nodes?.length) return null;
  const defaultSize = cmd.getOptions()?.defaultSize ?? 16;
  const defaultFont = cmd.getOptions()?.defaultFont ?? 'SimSun';
  const sizes = new Set<number>();
  const fonts = new Set<string>();
  visitTextStyle(nodes, sizes, fonts, defaultSize, defaultFont);
  if (!sizes.size && !fonts.size) return null;
  return {
    font: fonts.size === 1 ? [...fonts][0] : undefined,
    size: sizes.size === 1 ? [...sizes][0] : undefined,
  };
}

/** 整表、选区、光标前一个字，都读文字上的字号，不用被重置成小四的指示器。 */
function readLiveTextStyle(): { font?: string; size?: number } {
  const cmd = props.command;
  const indicated = { font: props.rangeStyle.font, size: props.rangeStyle.size };
  if (!cmd) return indicated;
  const range = cmd.getRange();
  if (range?.isCrossRowCol && range.tableId) {
    const table = cmd
      .getElementById({ id: range.tableId })
      .find((el) => el.type === ElementType.TABLE);
    if (table?.trList?.length) {
      const startTr = Math.min(range.startTrIndex ?? 0, range.endTrIndex ?? 0);
      const endTr = Math.max(range.startTrIndex ?? 0, range.endTrIndex ?? 0);
      const startTd = Math.min(range.startTdIndex ?? 0, range.endTdIndex ?? 0);
      const endTd = Math.max(range.startTdIndex ?? 0, range.endTdIndex ?? 0);
      const nodes: IElement[] = [];
      for (let row = startTr; row <= endTr; row++) {
        for (let col = startTd; col <= endTd; col++) {
          const cell = table.trList[row]?.tdList?.[col]?.value;
          if (cell?.length) nodes.push(...cell);
        }
      }
      const fromTable = styleFromNodes(nodes);
      if (fromTable?.size || fromTable?.font) return fromTable;
    }
  }
  const ctx = cmd.getRangeContext();
  if (ctx && !ctx.isCollapsed && ctx.selectionElementList?.length) {
    const fromSelection = styleFromNodes(ctx.selectionElementList);
    if (fromSelection?.size || fromSelection?.font) return fromSelection;
  }
  const before = cmd.getSurroundElementList({ direction: SurroundPosition.BEFORE, length: 1 })?.[0];
  const caretNode = before?.size ? before : ctx?.startElement;
  const fromCaret = styleFromNodes(caretNode ? [caretNode] : undefined);
  if (fromCaret?.size || fromCaret?.font) return fromCaret;
  const controlSize = readActiveControlSize();
  if (controlSize) return { size: controlSize, font: indicated.font };
  return indicated;
}

function onRibbonPointerDown(event: PointerEvent) {
  const target = event.target;
  if (!(target instanceof Element) || !target.closest('.rib-select--size')) return;
  frozenStyle.value = readLiveTextStyle();
  holdSizeEcho.value = true;
}

const sizeMenuOpen = ref(false);

function onSizeVisible(open: boolean) {
  sizeMenuOpen.value = open;
  if (open && !holdSizeEcho.value) {
    frozenStyle.value = readLiveTextStyle();
    holdSizeEcho.value = true;
  }
  if (!open) {
    holdSizeEcho.value = false;
    frozenStyle.value = null;
  }
}

const displayFont = computed(() => {
  if (holdSizeEcho.value && frozenStyle.value?.font) return frozenStyle.value.font;
  return readLiveTextStyle().font || props.rangeStyle.font;
});
const displaySize = computed(() => {
  if (holdSizeEcho.value && frozenStyle.value) return frozenStyle.value.size || undefined;
  return readLiveTextStyle().size || props.rangeStyle.size || undefined;
});

watch(
  () => props.rangeStyle,
  () => {
    if (holdSizeEcho.value || sizeMenuOpen.value) return;
    frozenStyle.value = null;
  },
);

/** 插入指定行列的表格（新表行高用模板默认 40 磅） */
function insertTable(row: number, col: number) {
  run((cmd) => {
    cmd.executeInsertTable(row, col);
    const { endIndex } = cmd.getRange();
    const main = cmd.getValue()?.data?.main;
    const el = main?.[endIndex];
    if (el?.type !== ElementType.TABLE || !el.id) return;
    const px = TABLE_ROW_HEIGHT_40PT;
    cmd.executeUpdateElementById({
      id: el.id,
      properties: {
        rowMargin: 0,
        trList: (el.trList ?? []).map((tr) => ({
          ...tr,
          height: px,
          minHeight: px,
        })),
      },
    });
  });
}

/** 设置项目符号或编号 */
function setList(type: ListType | null, style?: ListStyle) {
  run((cmd) => cmd.executeList(type, style));
}

/** 设置段落对齐 */
function setAlign(flex: RowFlex) {
  run((cmd) => cmd.executeRowFlex(flex));
}

/** 设置行距 */
function setRowMargin(margin: number | string) {
  run((cmd) => cmd.executeRowMargin(Number(margin)));
}

/** 与库 defaultTabWidth 一致：段首 Tab 一步 = 32px（小四约两字） */
function indentStepPx(): number {
  return props.command?.getOptions()?.defaultTabWidth ?? 32;
}

/** 缩进像素钳在可排范围内，首行允许负值（悬挂缩进） */
function clampIndentPx(value: number, allowNegative: boolean): number {
  if (!Number.isFinite(value)) return 0;
  const min = allowNegative ? -400 : 0;
  if (value < min) return min;
  if (value > 400) return 400;
  return Math.round(value);
}

const paraFirstPx = ref(0);
const paraLeftPx = ref(0);
const paraRightPx = ref(0);
const paraBeforePx = ref(0);
const paraAfterPx = ref(0);

/** 当前段是否有首行/悬挂缩进（属性，不是空格，删空白会整行没） */
const hasFirstLineIndent = computed(() => (props.rangeStyle.indentFirstLine ?? 0) !== 0);

/** 打开段落面板时用当前选区回填 */
function syncParagraphPanel() {
  paraFirstPx.value = props.rangeStyle.indentFirstLine ?? 0;
  paraLeftPx.value = props.rangeStyle.indentLeft ?? 0;
  paraRightPx.value = props.rangeStyle.indentRight ?? 0;
  paraBeforePx.value = props.rangeStyle.spacingBefore ?? 0;
  paraAfterPx.value = props.rangeStyle.spacingAfter ?? 0;
}

/** 开关首行缩进：有则清 0，无则套一步（与段首 Tab 相同） */
function toggleFirstLineIndent() {
  const step = indentStepPx();
  const next = hasFirstLineIndent.value ? 0 : step;
  run((cmd) => cmd.executeIndentFirstLine(next));
  paraFirstPx.value = next;
}

/**
 * 减少缩进：对齐库 Shift+Tab（先退左缩进，再退首行）。
 * 缩进是段落属性，不要靠选中行首空白再删。
 */
function decreaseIndent() {
  const step = indentStepPx();
  const left = props.rangeStyle.indentLeft ?? 0;
  const first = props.rangeStyle.indentFirstLine ?? 0;
  if (left > 0) {
    const next = clampIndentPx(left - step, false);
    run((cmd) => cmd.executeIndentLeft(next));
    paraLeftPx.value = next;
    return;
  }
  if (first !== 0) {
    run((cmd) => cmd.executeIndentFirstLine(0));
    paraFirstPx.value = 0;
  }
}

/** 增加缩进：对齐库段首 Tab（先出首行，再整段左缩进） */
function increaseIndent() {
  const step = indentStepPx();
  const left = props.rangeStyle.indentLeft ?? 0;
  const first = props.rangeStyle.indentFirstLine ?? 0;
  if (first <= 0) {
    const next = step;
    run((cmd) => cmd.executeIndentFirstLine(next));
    paraFirstPx.value = next;
    return;
  }
  const next = clampIndentPx(left + step, false);
  run((cmd) => cmd.executeIndentLeft(next));
  paraLeftPx.value = next;
}

/** 把面板里的首行/左右缩进写回当前段落 */
function applyParagraphIndents() {
  const first = clampIndentPx(Number(paraFirstPx.value), true);
  const left = clampIndentPx(Number(paraLeftPx.value), false);
  const right = clampIndentPx(Number(paraRightPx.value), false);
  paraFirstPx.value = first;
  paraLeftPx.value = left;
  paraRightPx.value = right;
  run((cmd) => {
    cmd.executeIndentFirstLine(first);
    cmd.executeIndentLeft(left);
    cmd.executeIndentRight(right);
  });
}

/** 把段前/段后距写回当前段落 */
function applyParagraphSpacing() {
  const before = clampSeparatorGap(Number(paraBeforePx.value));
  const after = clampSeparatorGap(Number(paraAfterPx.value));
  paraBeforePx.value = before;
  paraAfterPx.value = after;
  run((cmd) => {
    cmd.executeSpacingBefore(before);
    cmd.executeSpacingAfter(after);
  });
}

/** 清掉当前段全部缩进（含悬挂），不改正文 */
function clearParagraphIndent() {
  paraFirstPx.value = 0;
  paraLeftPx.value = 0;
  paraRightPx.value = 0;
  run((cmd) => {
    cmd.executeIndentFirstLine(0);
    cmd.executeIndentLeft(0);
    cmd.executeIndentRight(0);
  });
}

/** 段前段后距归零 */
function clearParagraphSpacing() {
  paraBeforePx.value = 0;
  paraAfterPx.value = 0;
  run((cmd) => {
    cmd.executeSpacingBefore(0);
    cmd.executeSpacingAfter(0);
  });
}

function isFillControlType(type: string | undefined) {
  return type === ControlType.TEXT || type === ControlType.NUMBER || type === ControlType.DATE;
}

/** 光标所在的文本/数字/日期控件。普通正文返回空。 */
function activeFillControl(): { conceptId: string; zone?: EditorZone } | null {
  const ctx = props.command?.getRangeContext();
  const control = (ctx?.startElement as { control?: FillControlNode } | undefined)?.control;
  if (!control?.conceptId || !isFillControlType(control.type)) return null;
  return { conceptId: control.conceptId, zone: ctx?.zone };
}

function zoneElements(
  data: { header?: IElement[]; main?: IElement[]; footer?: IElement[] },
  zone?: EditorZone,
): IElement[] | undefined {
  if (zone === EditorZone.HEADER) return data.header;
  if (zone === EditorZone.FOOTER) return data.footer;
  if (zone === EditorZone.MAIN) return data.main;
  return undefined;
}

/**
 * 库的 executeSize 只改选区元素。文本控件重排时用 control.value 上的 size，
 * 光标停在控件里时选区是折叠的，字号改不到已有内容。
 */
function paintFillControlStyle(patch: { size?: number; font?: string }): boolean {
  const cmd = props.command;
  const active = activeFillControl();
  if (!cmd || !active) return false;
  const data = cmd.getValue()?.data;
  if (!data) return false;
  const roots = active.zone
    ? [zoneElements(data, active.zone)]
    : [data.header, data.main, data.footer];
  let hit = false;
  const visit = (elements: IElement[] | undefined) => {
    if (!elements?.length) return;
    for (const el of elements) {
      const control = el.control as FillControlNode | undefined;
      if (control && control.conceptId === active.conceptId && isFillControlType(control.type)) {
        if (patch.size != null) control.size = patch.size;
        if (patch.font) control.font = patch.font;
        if (Array.isArray(control.value)) {
          for (const node of control.value) {
            if (!node || typeof node !== 'object') continue;
            if (patch.size != null) node.size = patch.size;
            if (patch.font) node.font = patch.font;
          }
        }
        hit = true;
      }
      const rows = el.trList;
      if (!rows?.length) continue;
      for (const row of rows) {
        for (const cell of row.tdList ?? []) visit(cell.value);
      }
    }
  };
  for (const root of roots) visit(root);
  if (!hit) return false;
  const range = cmd.getRange();
  cmd.executeSetValue(
    {
      header: data.header ?? [],
      main: data.main,
      footer: data.footer ?? [],
    },
    { isSetCursor: false },
  );
  if (range && range.startIndex >= 0 && range.endIndex >= 0) {
    cmd.executeSetRange(
      range.startIndex,
      range.endIndex,
      range.tableId,
      range.startTdIndex,
      range.endTdIndex,
      range.startTrIndex,
      range.endTrIndex,
    );
  }
  return true;
}

function readActiveControlSize(): number | null {
  const cmd = props.command;
  const active = activeFillControl();
  if (!cmd || !active) return null;
  const data = cmd.getValue()?.data;
  if (!data) return null;
  const roots = active.zone
    ? [zoneElements(data, active.zone)]
    : [data.header, data.main, data.footer];
  let found: number | null = null;
  const visit = (elements: IElement[] | undefined) => {
    if (!elements?.length || found != null) return;
    for (const el of elements) {
      const control = el.control as FillControlNode | undefined;
      if (control && control.conceptId === active.conceptId && isFillControlType(control.type)) {
        const fromValue = control.value?.find((node) => node?.size)?.size;
        found = control.size || fromValue || null;
        return;
      }
      for (const row of el.trList ?? []) {
        for (const cell of row.tdList ?? []) visit(cell.value);
      }
    }
  };
  for (const root of roots) visit(root);
  return found;
}

function isTableSelection(): boolean {
  return Boolean(props.command?.getRange()?.isCrossRowCol);
}

function paintNodeStyle(node: IElement, patch: { size?: number; font?: string }) {
  if (patch.size != null) node.size = patch.size;
  if (patch.font) node.font = patch.font;
  const control = node.control as FillControlNode | undefined;
  if (!control) return;
  if (patch.size != null) control.size = patch.size;
  if (patch.font) control.font = patch.font;
  if (Array.isArray(control.value)) {
    for (const inner of control.value) {
      if (inner && typeof inner === 'object') paintNodeStyle(inner, patch);
    }
  }
}

/**
 * 整表/跨格选中时库的 rangeStyle 锚在表格节点上，executeSize 有时拿不到单元格。
 * 直接改选中格子里的文字和填写控件。
 */
function paintTableSelectionStyle(patch: { size?: number; font?: string }): boolean {
  const cmd = props.command;
  const range = cmd?.getRange();
  if (!cmd || !range?.isCrossRowCol) return false;
  const data = cmd.getValue()?.data;
  if (!data) return false;
  const startTr = Math.min(range.startTrIndex ?? 0, range.endTrIndex ?? 0);
  const endTr = Math.max(range.startTrIndex ?? 0, range.endTrIndex ?? 0);
  const startTd = Math.min(range.startTdIndex ?? 0, range.endTdIndex ?? 0);
  const endTd = Math.max(range.startTdIndex ?? 0, range.endTdIndex ?? 0);
  let hit = false;
  const walk = (elements: IElement[] | undefined) => {
    if (!elements?.length) return;
    for (const el of elements) {
      if (el.type !== ElementType.TABLE || !el.trList?.length) continue;
      if (range.tableId && el.id && el.id !== range.tableId) continue;
      for (let row = startTr; row <= endTr; row++) {
        const cells = el.trList[row]?.tdList ?? [];
        const from = range.tableId ? startTd : 0;
        const to = range.tableId ? endTd : cells.length - 1;
        for (let col = from; col <= to; col++) {
          const nodes = cells[col]?.value;
          if (!nodes?.length) continue;
          for (const node of nodes) paintNodeStyle(node, patch);
          hit = true;
        }
      }
    }
  };
  walk(data.header);
  walk(data.main);
  walk(data.footer);
  if (!hit) return false;
  cmd.executeSetValue(
    {
      header: data.header ?? [],
      main: data.main,
      footer: data.footer ?? [],
    },
    { isSetCursor: false },
  );
  if (range.startIndex >= 0 && range.endIndex >= 0) {
    cmd.executeSetRange(
      range.startIndex,
      range.endIndex,
      range.tableId,
      range.startTdIndex,
      range.endTdIndex,
      range.startTrIndex,
      range.endTrIndex,
    );
  }
  return true;
}

/** 设置字体 */
function setFont(font: string) {
  if (!font) return;
  if (isTableSelection()) {
    if (!paintTableSelectionStyle({ font })) {
      run((cmd) => cmd.executeFont(font));
    }
  } else if (!paintFillControlStyle({ font })) {
    run((cmd) => cmd.executeFont(font));
  }
  if (frozenStyle.value) frozenStyle.value = { ...frozenStyle.value, font };
}

/** 设置字号。整表选中时改单元格文字，不能只改当前填写控件。 */
function setSize(size: number | string) {
  const next = Number(size);
  if (!Number.isFinite(next) || next <= 0) return;
  if (isTableSelection()) {
    if (!paintTableSelectionStyle({ size: next })) {
      run((cmd) => cmd.executeSize(next));
    }
  } else if (!paintFillControlStyle({ size: next })) {
    run((cmd) => cmd.executeSize(next));
  }
  if (frozenStyle.value) frozenStyle.value = { ...frozenStyle.value, size: next };
}

/** 增大/减小字号；在文本控件内改控件内容的字号 */
function shiftSize(delta: number) {
  const cmd = props.command;
  const current = readActiveControlSize() ?? props.rangeStyle.size;
  if (cmd && current) {
    const options = cmd.getOptions();
    let next = current + delta;
    if (next < options.minSize) next = options.minSize;
    if (next > options.maxSize) next = options.maxSize;
    if (paintFillControlStyle({ size: next })) {
      if (frozenStyle.value) frozenStyle.value = { ...frozenStyle.value, size: next };
      return;
    }
  }
  run((c) => (delta > 0 ? c.executeSizeAdd() : c.executeSizeMinus()));
}

/** 设置文字颜色；有色值时写入「上次颜色」供主按钮复用 */
function setColor(color: string | null) {
  if (color) lastFontColor.value = color;
  else lastFontColor.value = '#000000';
  run((cmd) => cmd.executeColor(color));
  colorPanelOpen.value = false;
}

/** 点字体颜色主区：直接套用上次颜色（与 Word 一致） */
function applyLastFontColor() {
  run((cmd) => cmd.executeColor(lastFontColor.value));
}

/** 设置高亮色；有色值时写入上次色，「无颜色」不覆盖上次色 */
function setHighlight(color: string | null) {
  if (color) lastHighlightColor.value = color;
  run((cmd) => cmd.executeHighlight(color));
  highlightPanelOpen.value = false;
}

/** 点高亮主区：直接套用上次高亮色 */
function applyLastHighlight() {
  run((cmd) => cmd.executeHighlight(lastHighlightColor.value));
}

/** 应用 Word 预制页边距 */
function applyMargin(label: string) {
  const hit = MARGIN_PRESETS.find((item) => item.label === label);
  if (!hit) return;
  run((cmd) => cmd.executeSetPaperMargin(hit.value));
}

/** 把库的 dashArray 认成实线 / 虚线 / 点线 */
function dashKeyOf(dash: number[] | undefined): SeparatorStyleKey {
  const joined = (dash ?? []).join(',');
  if (joined === '6,4') return 'dashed';
  if (joined === '1.5,2' || joined === '1,1' || joined === '2,2') return 'dotted';
  return 'solid';
}

/** 打开横线面板时，若光标在分割线上则回填样式 */
function syncSeparatorPanel() {
  const cmd = props.command;
  separatorHasTarget.value = false;
  if (!cmd) return;
  const index = findSeparatorIndex(cmd);
  const pack = activeZoneList(cmd);
  if (index < 0 || !pack) return;
  const el = pack.list[index];
  if (!el || el.type !== ElementType.SEPARATOR) return;
  separatorHasTarget.value = true;
  separatorStyle.value = dashKeyOf(el.dashArray);
  separatorWidth.value = el.lineWidth ?? 1.15;
  separatorColor.value = el.color || '#000000';
}

function separatorPayload(): { dash: number[]; option: { lineWidth: number; color: string } } {
  const style = SEPARATOR_STYLES.find((item) => item.key === separatorStyle.value);
  return {
    dash: style?.dash ?? [],
    option: { lineWidth: separatorWidth.value, color: separatorColor.value },
  };
}

/** 把当前线型/粗细/颜色写到已有横线，或在光标处插入 */
function applySeparator() {
  run((cmd) => {
    const { dash, option } = separatorPayload();
    const index = findSeparatorIndex(cmd);
    const pack = activeZoneList(cmd);
    if (index >= 0 && pack) {
      const el = pack.list[index];
      if (el?.id) {
        cmd.executeUpdateElementById({
          id: el.id,
          properties: {
            dashArray: dash,
            lineWidth: option.lineWidth,
            color: option.color,
          },
        });
        separatorHasTarget.value = true;
        return;
      }
      const nextList = pack.list.map((item, i) =>
        i === index
          ? {
              ...item,
              id: item.id || `emr-sep-${index}`,
              dashArray: dash,
              lineWidth: option.lineWidth,
              color: option.color,
            }
          : item,
      );
      const range = cmd.getRange();
      cmd.executeSetValue(zoneWritePayload(pack.data, pack.zone, nextList), {
        isSetCursor: false,
      });
      if (range && range.startIndex >= 0 && range.endIndex >= 0) {
        cmd.executeSetRange(
          range.startIndex,
          range.endIndex,
          range.tableId,
          range.startTdIndex,
          range.endTdIndex,
          range.startTrIndex,
          range.endTrIndex,
        );
      }
      separatorHasTarget.value = true;
      return;
    }
    cmd.executeSeparator(dash, option);
    const after = activeZoneList(cmd);
    if (after) {
      const inserted = findSeparatorIndexFallback(cmd, after);
      const tight = inserted >= 0 ? tightenSeparatorAbove(after.list, inserted) : null;
      if (tight) {
        cmd.executeSetValue(zoneWritePayload(after.data, after.zone, tight.list), {
          isSetCursor: false,
        });
        cmd.executeSetRange(tight.index, tight.index);
      }
    }
    separatorHasTarget.value = true;
  });
}

/** 点线型：已有横线则立刻改，否则只记住下次插入用的样式 */
function pickSeparatorStyle(key: SeparatorStyleKey) {
  separatorStyle.value = key;
  if (separatorHasTarget.value) applySeparator();
}

/** 颜色/粗细改完：已有横线则立刻套上 */
function onSeparatorChromeChange() {
  if (separatorHasTarget.value) applySeparator();
}

/**
 * 上下挪横线：优先改与上方内容的间距；贴死后再删空行。
 * dir=1 下移，dir=-1 上移。
 */
function nudgeSeparator(dir: 1 | -1) {
  const cmd = props.command;
  if (!cmd) return;
  const pack = activeZoneList(cmd);
  if (!pack) return;
  const index = findSeparatorIndexFallback(cmd, pack);
  if (index < 0) return;
  const moved = nudgeSeparatorList(pack.list, index, dir);
  if (!moved) return;
  run((nextCmd) => {
    nextCmd.executeSetValue(zoneWritePayload(pack.data, pack.zone, moved.list), {
      isSetCursor: false,
    });
    nextCmd.executeSetRange(moved.index, moved.index);
    separatorHasTarget.value = true;
  });
}

/** 打开本地图片选择 */
function pickImage() {
  imageInputRef.value?.click();
}

/** 把选中的图片插入文档 */
function onImageFile(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) return;
  const reader = new FileReader();
  reader.onload = () => {
    const value = String(reader.result || '');
    const img = new Image();
    img.onload = () => {
      let width = img.width;
      let height = img.height;
      const max = 460;
      if (width > max) {
        height = Math.round((height * max) / width);
        width = max;
      }
      run((cmd) => cmd.executeImage({ value, width, height }));
    };
    img.src = value;
  };
  reader.readAsDataURL(file);
}

/** 打开插入控件弹窗 */
function openWidget(kind: InsertWidgetKind) {
  widgetKind.value = kind;
  widgetOpen.value = true;
}

/** 弹窗确认后插入填写控件 */
function onWidgetConfirm(result: InsertWidgetResult) {
  const typeMap: Record<InsertWidgetKind, ControlType> = {
    text: ControlType.TEXT,
    number: ControlType.NUMBER,
    select: ControlType.SELECT,
    radio: ControlType.RADIO,
    date: ControlType.DATE,
    checkbox: ControlType.CHECKBOX,
  };
  const placeholder =
    result.kind === 'checkbox'
      ? result.placeholder
      : result.placeholder || `请在这里填写${result.label}`;
  run((cmd) =>
    cmd.executeInsertControl(
      buildControlElement({
        type: typeMap[result.kind],
        placeholder,
        options: result.options,
      }),
    ),
  );
}

/** 切换页眉 / 正文 / 页脚 */
function setZone(zone: EditorZone) {
  run((cmd) => cmd.executeSetZone(zone));
}
</script>

<template>
  <div
    class="office-ribbon"
    v-bind="{ [EDITOR_COMPONENT]: EditorComponent.MENU }"
    @pointerdown.capture="onRibbonPointerDown"
  >
    <input
      ref="imageInputRef"
      class="word-toolbar__file"
      type="file"
      accept="image/*"
      @change="onImageFile"
    />

    <!-- 站内操作列可挂最左（门诊：图二整块） -->
    <template v-if="($slots.print || $slots.host) && stationPosition === 'start'">
      <div class="rib-col rib-col--station rib-col--station-start">
        <div class="rib-col__line">
          <slot name="print" />
        </div>
        <div v-if="$slots.host" class="rib-col__line">
          <slot name="host" />
        </div>
      </div>
      <span class="rib-vline" aria-hidden="true" />
    </template>

    <div class="office-ribbon__scroll">
      <div class="rib-col">
        <div class="rib-col__line">
          <RibbonBtn
            title="撤销 Ctrl+Z"
            :disabled="!rangeStyle.undo"
            @click="run((c) => c.executeUndo())"
          >
            <RibSvg>
              <path d="M3.5 7.5h6.2a3.3 3.3 0 1 1 0 6.6H8" />
              <path d="M3.5 7.5 6.2 4.8M3.5 7.5 6.2 10" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn
            title="重做 Ctrl+Y"
            :disabled="!rangeStyle.redo"
            @click="run((c) => c.executeRedo())"
          >
            <RibSvg>
              <path d="M12.5 7.5H6.3a3.3 3.3 0 1 0 0 6.6H8" />
              <path d="M12.5 7.5 9.8 4.8M12.5 7.5 9.8 10" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn
            title="格式刷"
            :active="rangeStyle.painter"
            @click="run((c) => c.executePainter({ isDblclick: false }))"
          >
            <RibSvg>
              <path d="M3 12.5h4l6-6-2.2-2.2-6 6V12.5Z" />
              <path d="M10.2 4.8 12.5 2.5l1.2 1.2-2.3 2.3" />
            </RibSvg>
          </RibbonBtn>
          <el-select
            class="rib-select rib-select--font"
            :model-value="displayFont || undefined"
            filterable
            @change="setFont"
          >
            <el-option
              v-for="font in FONT_OPTIONS"
              :key="font.value"
              :label="font.label"
              :value="font.value"
              @click="setFont(font.value)"
            />
          </el-select>
          <el-select
            class="rib-select rib-select--size"
            :model-value="displaySize"
            @visible-change="onSizeVisible"
            @change="setSize"
          >
            <el-option
              v-for="item in FONT_SIZE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
              @click="setSize(item.value)"
            />
          </el-select>
          <RibbonBtn title="增大字号" @click="shiftSize(2)">
            <span class="rib-glyph">A+</span>
          </RibbonBtn>
          <RibbonBtn title="减小字号" @click="shiftSize(-2)">
            <span class="rib-glyph">A-</span>
          </RibbonBtn>
          <el-dropdown
            trigger="click"
            @command="(item: (typeof LIST_OPTIONS)[number]) => setList(item.type, item.style)"
          >
            <RibbonBtn title="项目符号与编号">
              <RibSvg>
                <circle cx="4" cy="4.2" r="1" fill="currentColor" stroke="none" />
                <circle cx="4" cy="8" r="1" fill="currentColor" stroke="none" />
                <circle cx="4" cy="11.8" r="1" fill="currentColor" stroke="none" />
                <path d="M7 4.2h6M7 8h6M7 11.8h6" />
              </RibSvg>
            </RibbonBtn>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-for="item in LIST_OPTIONS" :key="item.label" :command="item">
                  {{ item.label }}
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-dropdown trigger="click" @command="setRowMargin">
            <RibbonBtn :title="lineSpacingLabel">
              <RibSvg>
                <path d="M4 3.5v9" />
                <path d="M4 3.5 2.4 5.2M4 3.5 5.6 5.2" />
                <path d="M4 12.5 2.4 10.8M4 12.5 5.6 10.8" />
                <path d="M8 5h6M8 8h6M8 11h6" />
              </RibSvg>
            </RibbonBtn>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-for="item in LINE_SPACING_PRESETS"
                  :key="item.value"
                  :command="item.value"
                  :class="{ 'is-picked': rangeStyle.rowMargin === item.value }"
                >
                  {{ item.label }}
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
        <div class="rib-col__line">
          <RibbonBtn title="加粗" :active="rangeStyle.bold" @click="run((c) => c.executeBold())">
            <span class="rib-glyph rib-glyph--bold">B</span>
          </RibbonBtn>
          <RibbonBtn
            title="斜体"
            :active="rangeStyle.italic"
            @click="run((c) => c.executeItalic())"
          >
            <span class="rib-glyph rib-glyph--italic">I</span>
          </RibbonBtn>
          <RibbonBtn
            title="下划线"
            :active="rangeStyle.underline"
            @click="run((c) => c.executeUnderline())"
          >
            <span class="rib-glyph rib-glyph--underline">U</span>
          </RibbonBtn>
          <RibbonBtn
            title="删除线"
            :active="rangeStyle.strikeout"
            @click="run((c) => c.executeStrikeout())"
          >
            <span class="rib-glyph rib-glyph--strike">ab</span>
          </RibbonBtn>
          <RibbonBtn
            title="上标"
            :active="rangeStyle.type === ElementType.SUPERSCRIPT"
            @click="run((c) => c.executeSuperscript())"
          >
            <span class="rib-glyph rib-glyph--super">x²</span>
          </RibbonBtn>
          <RibbonBtn
            title="下标"
            :active="rangeStyle.type === ElementType.SUBSCRIPT"
            @click="run((c) => c.executeSubscript())"
          >
            <span class="rib-glyph rib-glyph--sub">x₂</span>
          </RibbonBtn>
          <div class="rib-color-split">
            <button
              type="button"
              class="rib-color-split__main"
              title="字体颜色"
              @click="applyLastFontColor"
            >
              <span class="rib-color-split__glyph">A</span>
              <i class="rib-color__bar" :style="{ background: lastFontColor }" />
            </button>
            <el-popover
              v-model:visible="colorPanelOpen"
              placement="bottom-start"
              :width="colorMoreOpen ? 340 : 228"
              trigger="click"
              :show-arrow="false"
              popper-class="word-color-popper"
              @hide="colorMoreOpen = false"
            >
              <template #reference>
                <button
                  type="button"
                  class="rib-color-split__caret"
                  :class="{ 'is-open': colorPanelOpen }"
                  title="字体颜色选项"
                  aria-label="字体颜色选项"
                >
                  <span class="rib-color-split__arrow" />
                </button>
              </template>
              <WordColorPanel
                :model-value="lastFontColor"
                :panel-visible="colorPanelOpen"
                @select="setColor"
                @more-change="colorMoreOpen = $event"
              />
            </el-popover>
          </div>
          <div class="rib-color-split">
            <button
              type="button"
              class="rib-color-split__main"
              title="文字高亮"
              @click="applyLastHighlight"
            >
              <RibSvg>
                <path d="M3.5 11.5 8 4.2l3.4 2.4-4.4 7.2H3.5v-2.3Z" />
                <path d="M8.2 4.5 10.5 2.6 13 4.4 10.6 6.4" />
              </RibSvg>
              <i class="rib-color__bar" :style="{ background: lastHighlightColor }" />
            </button>
            <el-popover
              v-model:visible="highlightPanelOpen"
              placement="bottom-start"
              :width="highlightMoreOpen ? 340 : 228"
              trigger="click"
              :show-arrow="false"
              popper-class="word-color-popper"
              @hide="highlightMoreOpen = false"
            >
              <template #reference>
                <button
                  type="button"
                  class="rib-color-split__caret"
                  :class="{ 'is-open': highlightPanelOpen }"
                  title="文字高亮选项"
                  aria-label="文字高亮选项"
                >
                  <span class="rib-color-split__arrow" />
                </button>
              </template>
              <WordColorPanel
                :model-value="rangeStyle.highlight"
                :panel-visible="highlightPanelOpen"
                auto-color="#FFFF00"
                auto-label="无颜色"
                @select="setHighlight"
                @more-change="highlightMoreOpen = $event"
              />
            </el-popover>
          </div>
          <RibbonBtn
            title="左对齐"
            :active="align === RowFlex.LEFT"
            @click="setAlign(RowFlex.LEFT)"
          >
            <RibSvg>
              <path d="M3 4h10M3 7h7M3 10h10M3 13h6" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn
            title="居中"
            :active="align === RowFlex.CENTER"
            @click="setAlign(RowFlex.CENTER)"
          >
            <RibSvg>
              <path d="M3 4h10M5 7h6M3 10h10M5.5 13h5" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn
            title="右对齐"
            :active="align === RowFlex.RIGHT"
            @click="setAlign(RowFlex.RIGHT)"
          >
            <RibSvg>
              <path d="M3 4h10M6 7h7M3 10h10M7 13h6" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn
            title="两端对齐"
            :active="align === RowFlex.ALIGNMENT || align === RowFlex.JUSTIFY"
            @click="setAlign(RowFlex.ALIGNMENT)"
          >
            <RibSvg>
              <path d="M3 4h10M3 7h10M3 10h10M3 13h10" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn
            title="首行缩进：段首 Tab 会产生，再点取消。不要选行首空白再删"
            :active="hasFirstLineIndent"
            @click="toggleFirstLineIndent"
          >
            <RibSvg>
              <path d="M3 3.4v9.2" />
              <path d="M3 4.2h4.5" />
              <path d="M7.5 4.2v2.4" />
              <path d="M7.5 8h6M3 11.6h10.5" />
            </RibSvg>
          </RibbonBtn>
          <el-popover
            placement="bottom-start"
            :width="280"
            trigger="click"
            @show="syncParagraphPanel"
          >
            <template #reference>
              <span class="rib-anchor">
                <RibbonBtn title="段落：缩进 / 段前段后距">
                  <RibSvg>
                    <path d="M3 4h10M6 8h7M3 12h10" />
                  </RibSvg>
                </RibbonBtn>
              </span>
            </template>
            <div class="para-picker">
              <div class="table-picker__hint">当前段落</div>
              <div class="table-picker__border-row">
                <label class="table-picker__field">
                  <span>首行缩进</span>
                  <input
                    v-model.number="paraFirstPx"
                    class="table-picker__number"
                    type="number"
                    min="-400"
                    max="400"
                    step="1"
                    title="正数首行缩进，负数悬挂缩进；回车或失焦生效"
                    @keydown.enter.prevent="applyParagraphIndents"
                    @change="applyParagraphIndents"
                  />
                  <span>px</span>
                </label>
                <button
                  type="button"
                  class="table-picker__ghost"
                  :class="{ 'is-on': hasFirstLineIndent }"
                  title="按两字宽开关首行缩进"
                  @click="toggleFirstLineIndent"
                >
                  {{ hasFirstLineIndent ? '取消' : '两字' }}
                </button>
              </div>
              <div class="table-picker__border-row">
                <label class="table-picker__field">
                  <span>左缩进</span>
                  <input
                    v-model.number="paraLeftPx"
                    class="table-picker__number"
                    type="number"
                    min="0"
                    max="400"
                    step="1"
                    @keydown.enter.prevent="applyParagraphIndents"
                    @change="applyParagraphIndents"
                  />
                  <span>px</span>
                </label>
                <label class="table-picker__field">
                  <span>右缩进</span>
                  <input
                    v-model.number="paraRightPx"
                    class="table-picker__number"
                    type="number"
                    min="0"
                    max="400"
                    step="1"
                    @keydown.enter.prevent="applyParagraphIndents"
                    @change="applyParagraphIndents"
                  />
                  <span>px</span>
                </label>
              </div>
              <div class="table-picker__border-row">
                <label class="table-picker__field">
                  <span>段前距</span>
                  <input
                    v-model.number="paraBeforePx"
                    class="table-picker__number"
                    type="number"
                    min="0"
                    max="120"
                    step="1"
                    @keydown.enter.prevent="applyParagraphSpacing"
                    @change="applyParagraphSpacing"
                  />
                  <span>px</span>
                </label>
                <label class="table-picker__field">
                  <span>段后距</span>
                  <input
                    v-model.number="paraAfterPx"
                    class="table-picker__number"
                    type="number"
                    min="0"
                    max="120"
                    step="1"
                    @keydown.enter.prevent="applyParagraphSpacing"
                    @change="applyParagraphSpacing"
                  />
                  <span>px</span>
                </label>
              </div>
              <div class="table-picker__border-row">
                <button
                  type="button"
                  class="table-picker__ghost"
                  title="首行/左/右缩进都清 0"
                  @click="clearParagraphIndent"
                >
                  清除缩进
                </button>
                <button
                  type="button"
                  class="table-picker__ghost"
                  title="段前段后距清 0"
                  @click="clearParagraphSpacing"
                >
                  清除段距
                </button>
                <button
                  type="button"
                  class="table-picker__ghost"
                  title="减少缩进，等同段首 Shift+Tab"
                  @click="decreaseIndent"
                >
                  减少
                </button>
                <button
                  type="button"
                  class="table-picker__ghost"
                  title="增加缩进，等同段首 Tab"
                  @click="increaseIndent"
                >
                  增加
                </button>
              </div>
              <p class="table-picker__hint table-picker__hint--sub">
                段首 Tab 会出首行缩进，这是段落属性不是空格。选中行首空白再删会整行没掉，用「取消」或 Shift+Tab。
              </p>
            </div>
          </el-popover>
        </div>
      </div>

      <span class="rib-vline" aria-hidden="true" />

      <div class="rib-col">
        <div class="rib-col__line">
          <RibbonBtn inline caption="图片" title="插入图片" @click="pickImage">
            <RibSvg>
              <rect x="2.4" y="3.4" width="11.2" height="9.2" rx="1" />
              <circle cx="6" cy="7" r="1.1" />
              <path d="M2.8 11.2 6.4 8.2l2.2 1.8 2.2-2.6 2.4 3.8" />
            </RibSvg>
          </RibbonBtn>
          <el-popover placement="bottom-start" :width="248" trigger="click" @show="syncTableBorder">
            <template #reference>
              <span class="rib-anchor">
                <RibbonBtn inline caption="表格" title="插入表格">
                  <RibSvg>
                    <rect x="2.4" y="3.2" width="11.2" height="9.6" rx="0.6" />
                    <path d="M2.4 6.4h11.2M2.4 9.6h11.2M6.1 3.2v9.6M9.9 3.2v9.6" />
                  </RibSvg>
                </RibbonBtn>
              </span>
            </template>
            <div class="table-picker">
              <div class="table-picker__hint">插入 {{ tableHover.row }} × {{ tableHover.col }}</div>
              <div class="table-picker__grid">
                <button
                  v-for="cell in 64"
                  :key="cell"
                  type="button"
                  class="table-picker__cell"
                  :class="{
                    'is-on':
                      Math.ceil(cell / 8) <= tableHover.row &&
                      ((cell - 1) % 8) + 1 <= tableHover.col,
                  }"
                  @mouseenter="
                    tableHover.row = Math.ceil(cell / 8);
                    tableHover.col = ((cell - 1) % 8) + 1;
                  "
                  @click="insertTable(tableHover.row, tableHover.col)"
                />
              </div>
              <div class="table-picker__ops">
                <button type="button" @click="run((c) => c.executeInsertTableTopRow())">
                  上方插行
                </button>
                <button type="button" @click="run((c) => c.executeInsertTableBottomRow())">
                  下方插行
                </button>
                <button type="button" @click="run((c) => c.executeInsertTableLeftCol())">
                  左侧插列
                </button>
                <button type="button" @click="run((c) => c.executeInsertTableRightCol())">
                  右侧插列
                </button>
                <button type="button" @click="run((c) => c.executeDeleteTableRow())">删除行</button>
                <button type="button" @click="run((c) => c.executeDeleteTableCol())">删除列</button>
                <button type="button" @click="run((c) => c.executeMergeTableCell())">合并</button>
                <button type="button" @click="run((c) => c.executeCancelMergeTableCell())">
                  拆分
                </button>
              </div>
              <div class="table-picker__border">
                <div class="table-picker__hint table-picker__hint--sub">当前表格边框 / 行高</div>
                <p v-if="!latchedTableId" class="table-picker__hint">先把光标放进表格</p>
                <template v-else>
                  <div class="table-picker__border-row">
                    <label class="table-picker__field">
                      <span>颜色</span>
                      <input
                        type="color"
                        :value="borderColor"
                        :class="{ 'is-transparent': borderTransparent }"
                        :title="borderTransparent ? '当前透明，选色后恢复' : '边框颜色'"
                        @change="onBorderColor"
                      />
                    </label>
                    <button
                      type="button"
                      class="table-picker__ghost"
                      :class="{ 'is-on': borderTransparent }"
                      title="边框透明"
                      @click="setBorderTransparent"
                    >
                      透明
                    </button>
                    <label class="table-picker__field">
                      <span>磅数</span>
                      <select :value="String(borderPt)" @change="onBorderPt">
                        <option v-for="pt in borderPtOptions" :key="pt" :value="String(pt)">
                          {{ pt }} 磅
                        </option>
                      </select>
                    </label>
                  </div>
                  <div class="table-picker__border-row">
                    <label class="table-picker__field">
                      <span>行高</span>
                      <input
                        v-model.number="rowHeightPt"
                        class="table-picker__number"
                        type="number"
                        min="1"
                        step="1"
                        title="选中行或当前行，单位磅；回车或失焦生效"
                        @keydown.enter.prevent="onRowHeightApply"
                        @change="onRowHeightApply"
                      />
                      <span>磅</span>
                    </label>
                  </div>
                  <div class="table-picker__border-row">
                    <label class="table-picker__field">
                      <span>表后距</span>
                      <input
                        v-model.number="tableAfterPx"
                        class="table-picker__number"
                        type="number"
                        min="0"
                        max="120"
                        step="1"
                        title="表格下方多留的间距，单位像素；默认 8px，加上正文上半行距后贴近 1.5 倍"
                        @keydown.enter.prevent="onTableAfterApply"
                        @change="onTableAfterApply"
                      />
                      <span>px</span>
                    </label>
                    <button
                      type="button"
                      class="table-picker__ghost"
                      title="按半份 1.5 倍行距（8px），正文行高不改"
                      @click="applyTableAfter(TABLE_AFTER_GAP_DEFAULT)"
                    >
                      贴行距
                    </button>
                    <button
                      type="button"
                      class="table-picker__ghost"
                      title="减小表后距"
                      @click="nudgeTableAfter(-1)"
                    >
                      −
                    </button>
                    <button
                      type="button"
                      class="table-picker__ghost"
                      title="增大表后距"
                      @click="nudgeTableAfter(1)"
                    >
                      +
                    </button>
                  </div>
                  <p class="table-picker__hint table-picker__hint--sub">
                    默认多留 8px（半份 1.5 倍行距），正文行高不变。页眉表贴横线时仍不加。
                  </p>
                </template>
              </div>
            </div>
          </el-popover>
          <RibbonBtn inline caption="分页" title="分页符" @click="run((c) => c.executePageBreak())">
            <RibSvg>
              <path d="M3.5 3.5h9v3.2h-9z" />
              <path d="M3.5 12.5h9v-3.2h-9z" />
              <path d="M3 8h10" stroke-dasharray="1.4 1.4" />
            </RibSvg>
          </RibbonBtn>
          <el-popover placement="bottom-start" :width="268" trigger="click" @show="syncSeparatorPanel">
            <template #reference>
              <span class="rib-anchor">
                <RibbonBtn
                  inline
                  caption="横线"
                  title="插入/设置横线；纸面上可拖动调位置"
                  :active="rangeStyle.type === ElementType.SEPARATOR"
                >
                  <RibSvg>
                    <path d="M2.5 8h11" />
                    <path d="M2.5 11h11" stroke-dasharray="2 1.6" />
                  </RibSvg>
                </RibbonBtn>
              </span>
            </template>
            <div class="sep-picker">
              <div class="table-picker__hint">线型</div>
              <div class="sep-picker__styles">
                <button
                  v-for="item in SEPARATOR_STYLES"
                  :key="item.key"
                  type="button"
                  class="sep-picker__style"
                  :class="{ 'is-on': separatorStyle === item.key }"
                  :title="item.label"
                  @click="pickSeparatorStyle(item.key)"
                >
                  <span
                    class="sep-picker__preview"
                    :class="`is-${item.key}`"
                    :style="{ borderColor: separatorColor }"
                  />
                  {{ item.label }}
                </button>
              </div>
              <div class="table-picker__border-row">
                <label class="table-picker__field">
                  <span>颜色</span>
                  <input v-model="separatorColor" type="color" @change="onSeparatorChromeChange" />
                </label>
                <label class="table-picker__field">
                  <span>粗细</span>
                  <select v-model.number="separatorWidth" @change="onSeparatorChromeChange">
                    <option v-for="w in SEPARATOR_WIDTH_PRESETS" :key="w" :value="w">
                      {{ w }} px
                    </option>
                  </select>
                </label>
              </div>
              <div class="sep-picker__ops">
                <button type="button" class="sep-picker__primary" @click="applySeparator()">
                  {{ separatorHasTarget ? '应用到横线' : '插入横线' }}
                </button>
                <button type="button" title="横线上移（靠近上方文字）" @click="nudgeSeparator(-1)">
                  上移
                </button>
                <button type="button" title="横线下移（远离上方文字）" @click="nudgeSeparator(1)">
                  下移
                </button>
              </div>
              <p class="table-picker__hint table-picker__hint--sub">
                表格贴线：把横线拖到顶或点「上移」，会去掉表下空行。格内字可贴底：表内右键 →
                垂直对齐 → 底端对齐。
              </p>
            </div>
          </el-popover>
          <RibbonBtn inline caption="文本" title="插入自由文本" @click="openWidget('text')">
            <RibSvg>
              <rect x="2.6" y="3.4" width="10.8" height="9.2" rx="1" />
              <path d="M5 6.2h6M5 8.4h4.4M5 10.6h5.2" />
            </RibSvg>
          </RibbonBtn>
        </div>
        <div class="rib-col__line">
          <RibbonBtn inline caption="下拉" title="插入下拉" @click="openWidget('select')">
            <RibSvg>
              <rect x="2.4" y="4.2" width="11.2" height="7.6" rx="1" />
              <path d="M6 7.2 8 9.4 10 7.2" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn inline caption="单选" title="插入单选" @click="openWidget('radio')">
            <RibSvg>
              <rect x="2.6" y="3.4" width="4.4" height="4.4" rx="0.6" />
              <rect x="2.6" y="8.6" width="4.4" height="4.4" rx="0.6" />
              <path d="M8.2 5.6h5.2M8.2 10.8h5.2" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn inline caption="日期" title="插入日期" @click="openWidget('date')">
            <RibSvg>
              <rect x="2.6" y="3.8" width="10.8" height="9" rx="1" />
              <path d="M2.6 7h10.8M6 3.2v2.2M10 3.2v2.2" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn inline caption="复选" title="插入复选" @click="openWidget('checkbox')">
            <RibSvg>
              <rect x="2.6" y="5.6" width="5" height="5" rx="0.6" />
              <path d="M3.6 8 4.8 9.2 7 6.8" />
              <path d="M9 8h4.4" />
            </RibSvg>
          </RibbonBtn>
          <el-dropdown trigger="click" @command="setZone">
            <RibbonBtn inline caption="页眉" title="页眉和页脚">
              <RibSvg>
                <rect x="3" y="2.6" width="10" height="10.8" />
                <path d="M3 5.4h10" />
              </RibSvg>
            </RibbonBtn>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item :command="EditorZone.HEADER">编辑页眉</el-dropdown-item>
                <el-dropdown-item :command="EditorZone.MAIN">回到正文</el-dropdown-item>
                <el-dropdown-item :command="EditorZone.FOOTER">编辑页脚</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </div>

      <span class="rib-vline" aria-hidden="true" />

      <div class="rib-col rib-col--page-ops">
        <!-- 两列网格：列宽以下边「查找替换 / 导出」为准，上边对齐 -->
        <div class="rib-page-grid">
          <el-dropdown class="rib-page-grid__cell" trigger="click" @command="applyMargin">
            <RibbonBtn inline caption="页边距" title="页边距">
              <RibSvg>
                <rect x="3" y="2.8" width="10" height="10.4" />
                <rect x="5" y="5" width="6" height="6" />
              </RibSvg>
            </RibbonBtn>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-for="item in MARGIN_PRESETS"
                  :key="item.label"
                  :command="item.label"
                >
                  {{ item.label }}
                  <span class="rib-hint">{{ item.hint }}</span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-popover
            class="rib-page-grid__cell"
            placement="bottom-start"
            :width="280"
            trigger="click"
          >
            <template #reference>
              <span class="rib-anchor rib-page-grid__hit">
                <RibbonBtn inline caption="标题" title="段落样式 / 标题">
                  <RibSvg>
                    <path d="M4 3.4h8M4 8h5.5M4 12.4h8" />
                  </RibSvg>
                </RibbonBtn>
              </span>
            </template>
            <div class="style-gallery">
              <button
                v-for="item in STYLE_GALLERY"
                :key="item.label"
                type="button"
                class="style-chip"
                :class="[item.klass, { 'is-on': titleValue === item.value }]"
                @click="titleValue = item.value"
              >
                {{ item.label }}
              </button>
            </div>
          </el-popover>
          <RibbonBtn
            class="rib-page-grid__cell"
            inline
            caption="查找替换"
            title="查找和替换 (Ctrl+H)"
            @click="emit('toggleFind')"
          >
            <RibSvg>
              <circle cx="7" cy="7" r="3.4" />
              <path d="M9.6 9.6 13 13" />
            </RibSvg>
          </RibbonBtn>
          <RibbonBtn
            class="rib-page-grid__cell"
            inline
            caption="导出"
            title="导出为 Word (.docx)"
            @click="void exportWord()"
          >
            <RibSvg>
              <path d="M4 2.5h5.2L12 5.3V13.5H4z" />
              <path d="M9.2 2.5V5.3H12" />
              <path d="M5.6 8.2h4.8M5.6 10.4h4.8M5.6 12.2h3.2" />
            </RibSvg>
          </RibbonBtn>
        </div>
        <RibbonBtn
          v-if="!$slots.host && !$slots.print"
          inline
          caption="打印"
          title="打印"
          @click="run((c) => c.executePrint())"
        >
          <RibSvg>
            <path d="M4.4 9.6V3.4h7.2v6.2" />
            <rect x="3" y="8.2" width="10" height="4.6" rx="0.6" />
            <path d="M5.2 11.2h5.6" />
          </RibSvg>
        </RibbonBtn>
      </div>
    </div>

    <template v-if="($slots.print || $slots.host) && stationPosition !== 'start'">
      <span class="rib-vline" aria-hidden="true" />
      <div class="rib-col rib-col--station">
        <div class="rib-col__line">
          <slot name="print" />
        </div>
        <div v-if="$slots.host" class="rib-col__line">
          <slot name="host" />
        </div>
      </div>
    </template>
  </div>
  <InsertWidgetDialog v-model="widgetOpen" :kind="widgetKind" @confirm="onWidgetConfirm" />
</template>
