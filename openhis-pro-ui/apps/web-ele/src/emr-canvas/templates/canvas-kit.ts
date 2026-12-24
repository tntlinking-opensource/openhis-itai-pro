import {
  ControlType,
  ElementType,
  FlexDirection,
  RowFlex,
  VerticalAlign,
  type IElement,
} from '@hufe921/canvas-editor';

import { CHOICE_CONTROL_BOUNDARY, FILL_CONTROL_CHROME } from '#/emr-canvas/utils/canvas-controls';

let seq = 0;

export function resetIds() {
  seq = 0;
}

function nextId(prefix: string) {
  seq += 1;
  return `${prefix}_${String(seq).padStart(3, '0')}`;
}

/** 96dpi：磅 → 像素 */
export function ptToPx(pt: number): number {
  return Math.round((pt * 96) / 72);
}

/**
 * 模板默认表格行高 = 编辑器 `table.defaultTrMinHeight`（24px）。
 * 历史名 TABLE_ROW_HEIGHT_40PT 保留作别名，避免旧 import 断裂。
 */
export const TABLE_DEFAULT_ROW_HEIGHT = 24;
export const TABLE_ROW_HEIGHT_40PT = TABLE_DEFAULT_ROW_HEIGHT;

export function t(value: string, extra?: Partial<IElement>): IElement {
  return { font: 'SimSun', size: 16, value, ...extra };
}

export function b(value: string, extra?: Partial<IElement>): IElement {
  return { font: 'SimSun', size: 16, value, bold: true, ...extra };
}

export function nl(): IElement {
  return { value: '\n' };
}

export function fill(label: string, conceptId?: string, minWidth?: number, placeholder?: string): IElement {
  return {
    type: ElementType.CONTROL,
    value: '',
    control: {
      type: ControlType.TEXT,
      value: null,
      placeholder: placeholder ?? label,
      conceptId: conceptId ?? nextId('fill'),
      ...FILL_CONTROL_CHROME,
      underline: false,
      border: false,
      // 勿设过大 minWidth：画布会用空位把控件撑开
      ...(minWidth ? { minWidth } : {}),
    },
  };
}

/** 元数据 controlType → 纸面控件（与维护页 text/date/datetime/select/multi_select 对齐） */
export interface MetaControlAttrs {
  required?: boolean;
  allowDelete?: boolean;
  /** text / date / datetime / select / multi_select（后两者为选项类，展示方式另见 choiceDisplay） */
  controlType?: string;
  /** select / multi_select 静态选项；须可取 name+code */
  options?: Array<{ code?: string; label?: string; [key: string]: unknown }>;
  /** 日期展示格式；缺省按 date / datetime 默认 */
  formatPattern?: string;
  /**
   * 选项类落纸面展示：下拉 or 方块复选（默认下拉；侧栏/纸面右键可改；
   * 与定义层 select/multi_select 分离——定义只管选项与单多选语义）
   */
  choiceDisplay?: 'select' | 'checkbox';
}

function metaValueSets(
  options?: Array<{ code?: string; label?: string; [key: string]: unknown }>,
): { value: string; code: string }[] {
  if (!options?.length) return [];
  return options
    .map((item, index) => {
      const value = String(item.label ?? item.code ?? '').trim();
      if (!value) return null;
      const code = String(item.code ?? '').trim() || String(index + 1);
      return { value, code };
    })
    .filter((item): item is { value: string; code: string } => item != null);
}

/** 复选框选项末尾留空格，方块之间才有落点 */
function withCheckboxTrailingSpace(sets: { value: string; code: string }[]) {
  return sets.map((item) => {
    if (item.value.endsWith(' ')) return item;
    return { ...item, value: `${item.value} ` };
  });
}

function resolveMetaDateFormat(controlType: string, formatPattern?: string): string {
  const custom = String(formatPattern ?? '').trim();
  if (custom) return custom;
  return controlType === 'datetime' ? 'yyyy-MM-dd HH:mm' : 'yyyy-MM-dd';
}

export function meta(
  fieldKey: string,
  label: string,
  editable = false,
  attrs?: MetaControlAttrs,
): IElement {
  const controlType = String(attrs?.controlType ?? 'text').trim().toLowerCase() || 'text';
  const hasOptions = Array.isArray(attrs?.options) && attrs.options.length > 0;
  const isChoice =
    controlType === 'select' || controlType === 'multi_select' || hasOptions;
  // 模版设计传入 editable=true；写病历再按目录回填 disabled / 不可删。必填点插入时即带上，打开时也会按目录回填。
  const shared = {
    value: null as null,
    placeholder: label,
    conceptId: fieldKey,
    underline: false,
    border: false,
    disabled: !editable,
    ...(attrs?.required ? { required: true as const } : {}),
  };

  if (controlType === 'date' || controlType === 'datetime') {
    return {
      type: ElementType.CONTROL,
      value: '',
      control: {
        type: ControlType.DATE,
        dateFormat: resolveMetaDateFormat(controlType, attrs?.formatPattern),
        ...FILL_CONTROL_CHROME,
        ...shared,
      },
    };
  }

  if (isChoice) {
    const valueSets = metaValueSets(attrs?.options);
    const multi = controlType === 'multi_select';
    const display = attrs?.choiceDisplay === 'checkbox' ? 'checkbox' : 'select';

    if (display === 'checkbox') {
      return {
        type: ElementType.CONTROL,
        value: '',
        control: {
          type: ControlType.CHECKBOX,
          code: null,
          valueSets: withCheckboxTrailingSpace(valueSets),
          flexDirection: FlexDirection.ROW,
          // 单选语义：最多勾 1 项（视觉方块，等同单选）
          ...(multi ? {} : { max: 1 }),
          prefix: CHOICE_CONTROL_BOUNDARY,
          postfix: CHOICE_CONTROL_BOUNDARY,
          ...shared,
        },
      };
    }

    return {
      type: ElementType.CONTROL,
      value: '',
      control: {
        type: ControlType.SELECT,
        code: null,
        valueSets,
        ...(multi ? { isMultiSelect: true, multiSelectDelimiter: '、' } : {}),
        // 与文本元数据同款纸质填空认槽（非工具栏裸下拉）
        ...FILL_CONTROL_CHROME,
        ...shared,
      },
    };
  }

  return {
    type: ElementType.CONTROL,
    value: '',
    control: {
      type: ControlType.TEXT,
      ...FILL_CONTROL_CHROME,
      ...shared,
    },
  };
}

export function dateFill(conceptId: string, label: string): IElement {
  return {
    type: ElementType.CONTROL,
    value: '',
    control: {
      type: ControlType.DATE,
      value: null,
      placeholder: label,
      conceptId,
      dateFormat: 'yyyy-MM-dd HH:mm',
      ...FILL_CONTROL_CHROME,
      underline: false,
      border: false,
    },
  };
}

/** 是/否：方块勾选，且最多选 1 项（视觉上等同单选） */
export function yesNo(conceptId: string): IElement {
  return {
    type: ElementType.CONTROL,
    value: '',
    control: {
      type: ControlType.CHECKBOX,
      value: null,
      code: null,
      conceptId,
      max: 1,
      flexDirection: FlexDirection.ROW,
      prefix: CHOICE_CONTROL_BOUNDARY,
      postfix: CHOICE_CONTROL_BOUNDARY,
      valueSets: [
        { value: '是', code: 'Y' },
        { value: '否', code: 'N' },
      ],
    },
  };
}

export function box(code: string): IElement {
  return {
    type: ElementType.CHECKBOX,
    value: '',
    checkbox: { value: false, code },
  };
}

export function labeledBox(code: string, label: string): IElement[] {
  return [
    {
      type: ElementType.CONTROL,
      value: '',
      control: {
        type: ControlType.CHECKBOX,
        value: null,
        code: null,
        conceptId: code,
        flexDirection: FlexDirection.ROW,
        prefix: CHOICE_CONTROL_BOUNDARY,
        postfix: CHOICE_CONTROL_BOUNDARY,
        valueSets: [{ value: label, code }],
      },
    },
  ];
}

export function ynLine(label: string, conceptId: string): IElement[] {
  return [t(label), yesNo(conceptId)];
}

export interface CellSpec {
  value: IElement[];
  colspan?: number;
  rowspan?: number;
  verticalAlign?: VerticalAlign;
  backgroundColor?: string;
}

export function td(value: IElement[], extra?: Omit<CellSpec, 'value'>) {
  return {
    colspan: extra?.colspan ?? 1,
    rowspan: extra?.rowspan ?? 1,
    value: value.length ? value : [{ value: '' }],
    verticalAlign: extra?.verticalAlign ?? VerticalAlign.MIDDLE,
    ...(extra?.backgroundColor ? { backgroundColor: extra.backgroundColor } : {}),
  };
}

export function table(
  colWidths: number[],
  rows: CellSpec[][],
  rowHeight: number | number[] = TABLE_DEFAULT_ROW_HEIGHT,
): IElement {
  return {
    type: ElementType.TABLE,
    value: '',
    id: nextId('tbl'),
    width: colWidths.reduce((sum, item) => sum + item, 0),
    colgroup: colWidths.map((width) => ({ width })),
    trList: rows.map((cells, index) => {
      const height = Array.isArray(rowHeight)
        ? (rowHeight[index] ?? TABLE_DEFAULT_ROW_HEIGHT)
        : rowHeight;
      return {
        height,
        minHeight: height,
        tdList: cells.map((cell) => td(cell.value, cell)),
      };
    }),
  };
}

export function patientBar(): IElement {
  // 加宽列，避免占位文字在蓝底/边框下被挤成换行
  const col = 130;
  return table(
    [col, col, col, col, col],
    [
      [
        { value: [b('姓名：'), meta('patientName', '患者姓名')] },
        { value: [b('性别：'), meta('gender', '性别')] },
        { value: [b('年龄：'), meta('age', '年龄'), t(' 岁')] },
        { value: [b('科室：'), meta('deptName', '科室')] },
        { value: [b('门诊号：'), meta('medicalRecordNo', '病历号')] },
      ],
    ],
    TABLE_DEFAULT_ROW_HEIGHT,
  );
}

/** 页眉院名元素 id：带入元数据时只改文字 */
export const HOSPITAL_TITLE_ID = 'emrHospitalTitle';
export const EMR_LETTERHEAD_ID = 'emrLetterhead';
export const DOCUMENT_TITLE_ID = 'emrDocumentTitle';

function walkElements(elements: IElement[] | undefined, visit: (el: IElement) => boolean): boolean {
  if (!elements?.length) return false;
  for (const el of elements) {
    if (visit(el)) return true;
    const rows = el.trList;
    if (!rows?.length) continue;
    for (const row of rows) {
      for (const cell of row.tdList ?? []) {
        if (walkElements(cell.value, visit)) return true;
      }
    }
  }
  return false;
}

export function hospitalTitleEl(name: string): IElement {
  return {
    id: HOSPITAL_TITLE_ID,
    value: name,
    font: 'SimHei',
    size: 29,
    bold: true,
    rowFlex: RowFlex.CENTER,
    rowMargin: 1.05,
  };
}

function documentTitleEl(title: string): IElement {
  return {
    id: DOCUMENT_TITLE_ID,
    value: title,
    font: 'SimSun',
    size: 21,
    rowFlex: RowFlex.CENTER,
    rowMargin: 1.05,
  };
}

/** 模板页眉是否带院名槽（空白纸 header=[] 为否） */
export function headerHasHospitalTitleSlot(header: IElement[] | undefined): boolean {
  if (!header?.length) return false;
  return walkElements(header, (el) => {
    if (el.id === HOSPITAL_TITLE_ID) return true;
    return el.font === 'SimHei' && el.size === 29 && el.value === '医院名称';
  });
}

/** 只改院名文字；空白纸不插入页眉 */
export function replaceHeaderHospitalTitle(header: IElement[], hospital: string): IElement[] {
  const text = hospital.trim();
  if (!text || !headerHasHospitalTitleSlot(header)) return header;
  const next = JSON.parse(JSON.stringify(header)) as IElement[];
  let replaced = false;
  walkElements(next, (el) => {
    if (el.id !== HOSPITAL_TITLE_ID && !(el.font === 'SimHei' && el.size === 29 && el.value === '医院名称')) {
      return false;
    }
    el.value = text;
    el.id = HOSPITAL_TITLE_ID;
    el.font = 'SimHei';
    el.size = 29;
    el.bold = true;
    el.rowFlex = RowFlex.CENTER;
    replaced = true;
    return true;
  });
  return replaced ? next : header;
}

/** 页眉是否带文书标题槽（宋体 21 / emrDocumentTitle） */
export function headerHasDocumentTitleSlot(header: IElement[] | undefined): boolean {
  if (!header?.length) return false;
  return walkElements(header, (el) => {
    if (el.id === DOCUMENT_TITLE_ID) return true;
    return el.font === 'SimSun' && el.size === 21 && typeof el.value === 'string' && el.value.trim() !== '';
  });
}

/** 只改页眉文书标题；空白纸不插入 */
export function replaceHeaderDocumentTitle(header: IElement[], title: string): IElement[] {
  const text = title.trim();
  if (!text || !headerHasDocumentTitleSlot(header)) return header;
  const next = JSON.parse(JSON.stringify(header)) as IElement[];
  let replaced = false;
  walkElements(next, (el) => {
    if (
      el.id !== DOCUMENT_TITLE_ID &&
      !(el.font === 'SimSun' && el.size === 21 && typeof el.value === 'string' && el.value.trim() !== '')
    ) {
      return false;
    }
    el.value = text;
    el.id = DOCUMENT_TITLE_ID;
    el.font = 'SimSun';
    el.size = 21;
    el.rowFlex = RowFlex.CENTER;
    replaced = true;
    return true;
  });
  return replaced ? next : header;
}

/** 页眉：医院名称（黑体二号居中）+ 文书标题（宋体三号居中）+ 分隔线 */
export function pageHeader(title: string): IElement[] {
  const docTitle = title.trim() || '病历';
  return [
    hospitalTitleEl('医院名称'),
    { value: '\n', rowFlex: RowFlex.CENTER, rowMargin: 1 },
    documentTitleEl(docTitle),
    {
      type: ElementType.SEPARATOR,
      value: '',
      lineWidth: 1.15,
    },
  ];
}
