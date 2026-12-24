import { ControlType, ElementType, FlexDirection, type IElement } from '@hufe921/canvas-editor';

type ControlConfig = NonNullable<IElement['control']>;

function controlId(): string {
  return `ctl_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
}

/**
 * 单选/复选/下拉必须有前缀和后缀元素，画布才知道控件从哪到哪。
 * 空字符串不会生成边界：删除时左边界落到文首，光标也出不了控件。
 * 用词连接符，宽度为 0，不是换行符，纸面上不出现括号或空格。
 */
export const CHOICE_CONTROL_BOUNDARY = '\u2060';

/**
 * 文本/数字/日期：纸质填空认槽 + 零宽边界（与单选同一套 \u2060）。
 * 不要方括号：编辑/打印都不画、不占宽，避免打印藏括号窜行。
 * 绘图层（vite.canvas-editor-patch v17 纸质填空）：
 *   idle 空槽 / 已填 Word 填空底 #f0f8ff（aliceblue，α=1）+ 淡下划线认槽；
 *   悬停与编辑无底色；悬停/编辑只在整段槽头/槽尾加深小竖线。
 *   槽内末（末字、竖线内侧）仍是 editing；槽外右才是 POSTFIX。
 *   PREFIX/POSTFIX 纸面各 4px（打印仍 0）；打开稿时抹掉 minWidth，避免库在字后塞空位。
 */
export const FILL_CONTROL_CHROME = {
  prefix: CHOICE_CONTROL_BOUNDARY,
  postfix: CHOICE_CONTROL_BOUNDARY,
  /** 空槽 idle 底：Word 填空 aliceblue（字下背景，不改字色） */
  highlight: '#f0f8ff',
  /** 已填 idle 底（默认与空槽同色） */
  filledHighlight: '#f0f8ff',
  /** 悬停：无底色（仍画头尾竖线） */
  hoverHint: 'transparent',
  /** 真正编辑中：无底色（光标在 PLACEHOLDER/VALUE 内，含槽内末） */
  editHighlight: 'transparent',
  /** @deprecated 旧名，等同 editHighlight；保留以免模板展开引用断裂 */
  hoverHighlight: 'transparent',
  /** 悬停/编辑竖线：槽头/槽尾加深蓝 */
  edgeColor: '#2563eb',
} as const;

/** 历史浅蓝也当 chrome，打开旧稿时仍走打印去底 / 悬停逻辑 */
export const FILL_CONTROL_CHROME_LEGACY = '#eff6ff';

/** 填写槽占位字：纸质填空略深灰 */
export const FILL_CONTROL_PLACEHOLDER_COLOR = '#4b515a';

function isFillControlType(type: ControlType | string | undefined) {
  return type === ControlType.TEXT || type === ControlType.NUMBER || type === ControlType.DATE;
}

function isChoiceControlType(type: ControlType | string | undefined) {
  return type === ControlType.CHECKBOX || type === ControlType.RADIO || type === ControlType.SELECT;
}

/** 前后缀组件是否为填写类控件边界 */
function isFillBoundaryComponent(el: IElement): boolean {
  const comp = el.controlComponent;
  if (comp !== 'prefix' && comp !== 'postfix') return false;
  return isFillControlType(el.control?.type);
}

/** 元数据下拉（SELECT + conceptId）：与文本槽同款纸质填空认槽 */
function isMetaSelectControl(control: ControlConfig | undefined) {
  return !!control?.conceptId && control.type === ControlType.SELECT;
}

/** 只给填写类控件套蓝底 + 零宽边界；工具栏普通选项不带底；元数据下拉保留浅蓝 */
export function applyControlChrome(control: ControlConfig) {
  if (isFillControlType(control.type) || isMetaSelectControl(control)) {
    control.prefix = FILL_CONTROL_CHROME.prefix;
    control.postfix = FILL_CONTROL_CHROME.postfix;
    control.highlight = FILL_CONTROL_CHROME.highlight;
    // 库会在 POSTFIX 后塞空位撑到 minWidth，字后头空一大块。填写槽跟字形走。
    if (control.minWidth) delete control.minWidth;
    return;
  }
  if (isChoiceControlType(control.type)) {
    control.prefix = CHOICE_CONTROL_BOUNDARY;
    control.postfix = CHOICE_CONTROL_BOUNDARY;
    delete control.highlight;
  }
}

export function applyControlChromeInElements(elements: IElement[] | undefined) {
  if (!elements?.length) return;
  for (const el of elements) {
    if (el.control) applyControlChrome(el.control);
    // 展开节点：旧 `[` `]` / 其它边界统一洗成零宽；补上认槽色
    const metaSelectChrome =
      isMetaSelectControl(el.control) &&
      (el.controlComponent === 'prefix' ||
        el.controlComponent === 'postfix' ||
        !!el.controlComponent);
    if (isFillBoundaryComponent(el) || metaSelectChrome) {
      if (el.controlComponent === 'prefix' || el.controlComponent === 'postfix') {
        el.value = CHOICE_CONTROL_BOUNDARY;
      }
      el.highlight = FILL_CONTROL_CHROME.highlight;
      if (el.color === '#60a5fa') delete el.color;
    } else if (el.control && isFillControlType(el.control.type) && el.controlComponent) {
      el.highlight = FILL_CONTROL_CHROME.highlight;
    }
    const rows = el.trList;
    if (!rows?.length) continue;
    for (const row of rows) {
      for (const cell of row.tdList ?? []) {
        applyControlChromeInElements(cell.value);
      }
    }
  }
}

/**
 * 按 fieldKey（conceptId）把目录里的「必填」回写到纸面控件。
 * 旧模板未带 control.required 时，打开后也能画出红/绿点。
 */
export function applyMetadataRequiredInElements(
  elements: IElement[] | undefined,
  requiredByKey: ReadonlyMap<string, boolean>,
) {
  if (!elements?.length || !requiredByKey.size) return;
  for (const el of elements) {
    const key = String(el.control?.conceptId ?? '').trim();
    if (key && el.control && requiredByKey.has(key)) {
      el.control.required = requiredByKey.get(key) === true;
    }
    const rows = el.trList;
    if (!rows?.length) continue;
    for (const row of rows) {
      for (const cell of row.tdList ?? []) {
        applyMetadataRequiredInElements(cell.value, requiredByKey);
      }
    }
  }
}

/**
 * 按目录 allowDelete 回写 deletable（仅写病历运行时用）。
 * allowDelete=false → deletable=false；否则恢复默认可删。
 */
export function applyMetadataAllowDeleteInElements(
  elements: IElement[] | undefined,
  allowDeleteByKey: ReadonlyMap<string, boolean>,
) {
  if (!elements?.length || !allowDeleteByKey.size) return;
  for (const el of elements) {
    const key = String(el.control?.conceptId ?? '').trim();
    if (key && el.control && allowDeleteByKey.has(key)) {
      if (allowDeleteByKey.get(key) === false) {
        el.control.deletable = false;
      } else {
        delete el.control.deletable;
      }
    }
    const rows = el.trList;
    if (!rows?.length) continue;
    for (const row of rows) {
      for (const cell of row.tdList ?? []) {
        applyMetadataAllowDeleteInElements(cell.value, allowDeleteByKey);
      }
    }
  }
}

/**
 * 按目录 editableDefault 回写 disabled（仅写病历运行时用）。
 * editable=false → disabled=true；否则可编辑。
 */
export function applyMetadataEditableInElements(
  elements: IElement[] | undefined,
  editableByKey: ReadonlyMap<string, boolean>,
) {
  if (!elements?.length || !editableByKey.size) return;
  for (const el of elements) {
    const key = String(el.control?.conceptId ?? '').trim();
    if (key && el.control && editableByKey.has(key)) {
      el.control.disabled = editableByKey.get(key) !== true;
    }
    const rows = el.trList;
    if (!rows?.length) continue;
    for (const row of rows) {
      for (const cell of row.tdList ?? []) {
        applyMetadataEditableInElements(cell.value, editableByKey);
      }
    }
  }
}

/**
 * 模版设计态：清掉「不可删 / 只读」锁，设计时可自由改槽。
 * 必填（required）保留——红/绿点模版页也要画，由目录回填，不在这里删。
 */
export function clearMetadataRuntimeLocksInElements(elements: IElement[] | undefined) {
  if (!elements?.length) return;
  for (const el of elements) {
    const key = String(el.control?.conceptId ?? '').trim();
    if (key && el.control) {
      delete el.control.deletable;
      el.control.disabled = false;
    }
    const rows = el.trList;
    if (!rows?.length) continue;
    for (const row of rows) {
      for (const cell of row.tdList ?? []) {
        clearMetadataRuntimeLocksInElements(cell.value);
      }
    }
  }
}

export type ControlOption = { code: string; label: string };

function toValueSets(options?: string[] | ControlOption[]) {
  const source = options?.length ? options : ['选项1', '选项2'];
  return source
    .map((item, index) => {
      if (typeof item === 'string') {
        const value = item.trim();
        return value ? { value, code: String(index + 1) } : null;
      }
      const value = item.label.trim();
      const code = item.code.trim() || String(index + 1);
      return value ? { value, code } : null;
    })
    .filter((item): item is { value: string; code: string } => Boolean(item));
}

/** 选项末尾留一个空格，两个方框之间才有地方落光标、回车和继续输入 */
function withTrailingSpace(sets: { value: string; code: string }[]) {
  return sets.map((item) => {
    if (item.value.endsWith(' ')) return item;
    return { ...item, value: `${item.value} ` };
  });
}

/**
 * 单选在画布里只能画圆；需要方块时转成 checkbox 并限制最多选 1 项。
 */
function resolveType(type: ControlType): ControlType {
  if (type === ControlType.RADIO) return ControlType.CHECKBOX;
  return type;
}

export function buildControlElement(input: {
  type: ControlType;
  placeholder?: string;
  options?: string[] | ControlOption[];
}): IElement {
  const type = resolveType(input.type);
  const isChoice = type === ControlType.CHECKBOX || type === ControlType.SELECT;
  const valueSets = toValueSets(input.options);
  const placeholder =
    input.placeholder?.trim() ||
    (type === ControlType.DATE ? '请选择日期' : isChoice ? '请选择' : '请在这里填写');
  const base: ControlConfig = {
    type,
    value: null,
    placeholder,
    conceptId: controlId(),
    underline: false,
    border: false,
  };
  applyControlChrome(base);

  if (type === ControlType.SELECT) {
    base.code = null;
    base.valueSets = valueSets;
  }
  if (type === ControlType.CHECKBOX) {
    base.code = null;
    base.flexDirection = FlexDirection.ROW;
    const options = valueSets.length ? valueSets : toValueSets(['选项']);
    base.valueSets = withTrailingSpace(options);
    if (input.type === ControlType.RADIO) {
      base.max = 1;
    }
  }
  if (type === ControlType.DATE) {
    base.dateFormat = 'yyyy-MM-dd';
  }

  return {
    type: ElementType.CONTROL,
    value: '',
    control: base,
  };
}
