/**
 * 门诊日志字段显隐（产品默认全集；院点可整文件 override）。
 *
 * 院点 override 落点：
 * `projects/project-H{code}/overrides/views/outpatient/doctor-station/outpatient-log/outpatient-log-fields.config.ts`
 * 须以 `#/views/outpatient/doctor-station/outpatient-log/outpatient-log-fields.config` 导入。
 */
import type { OutpatientLogFieldKey } from './outpatient-log.types';

/** 字段元数据：表单 label + 报表列 prop（枚举类用 Text 列） */
export interface OutpatientLogFieldMeta {
  key: OutpatientLogFieldKey;
  label: string;
  /** 报表行展示字段（缺省同 key） */
  reportProp?: string;
  /** 表单只读 */
  readonly?: boolean;
  /** 表单控件：text / select / radio / textarea / onset / diagnosis（弹出选诊断） */
  control?: 'text' | 'select' | 'radio' | 'textarea' | 'onset' | 'diagnosis';
  minWidth?: number;
}

/** 产品字段全集（顺序即表单/报表默认列序） */
export const OUTPATIENT_LOG_FIELD_CATALOG: readonly OutpatientLogFieldMeta[] = [
  { key: 'visitDate', label: '就诊日期', readonly: true, control: 'text', minWidth: 110 },
  { key: 'patientName', label: '姓名', control: 'text', minWidth: 88 },
  {
    key: 'genderEnum',
    label: '性别',
    reportProp: 'genderEnumText',
    control: 'select',
    minWidth: 72,
  },
  { key: 'ageText', label: '年龄', readonly: true, control: 'text', minWidth: 72 },
  { key: 'idCard', label: '身份证号', control: 'text', minWidth: 168 },
  {
    key: 'prfsEnum',
    label: '职业',
    reportProp: 'prfsEnumText',
    control: 'select',
    minWidth: 100,
  },
  {
    key: 'populationCategoryText',
    label: '人群分类',
    readonly: true,
    control: 'text',
    minWidth: 100,
  },
  { key: 'address', label: '现住址', control: 'text', minWidth: 160 },
  { key: 'phone', label: '联系电话', control: 'text', minWidth: 120 },
  { key: 'onsetText', label: '发病日期', control: 'onset', minWidth: 120 },
  {
    key: 'firstEnum',
    label: '初诊/复诊',
    reportProp: 'firstEnumText',
    control: 'radio',
    minWidth: 96,
  },
  { key: 'preliminaryDiagnosis', label: '初步诊断', control: 'textarea', minWidth: 140 },
  { key: 'treatmentMethod', label: '治疗方法', control: 'textarea', minWidth: 140 },
  { key: 'healthGuidance', label: '健康指导', control: 'textarea', minWidth: 140 },
  { key: 'doctorName', label: '医师', readonly: true, control: 'text', minWidth: 88 },
] as const;

/** 产品默认：全集 */
export const OUTPATIENT_LOG_VISIBLE_ALL: readonly OutpatientLogFieldKey[] =
  OUTPATIENT_LOG_FIELD_CATALOG.map((f) => f.key);

/**
 * 当前构建可见字段键（产品默认全集；院点可整文件 override）。
 * 须经 `#/` 导入本配置。
 */
export const OUTPATIENT_LOG_VISIBLE_FIELD_KEYS: readonly OutpatientLogFieldKey[] =
  OUTPATIENT_LOG_VISIBLE_ALL;

const catalogByKey = new Map(OUTPATIENT_LOG_FIELD_CATALOG.map((f) => [f.key, f]));

/** 按可见键解析字段元数据（保持院点可见顺序） */
export function resolveOutpatientLogVisibleFields(
  keys: readonly OutpatientLogFieldKey[] = OUTPATIENT_LOG_VISIBLE_FIELD_KEYS,
): OutpatientLogFieldMeta[] {
  const list: OutpatientLogFieldMeta[] = [];
  for (const key of keys) {
    const meta = catalogByKey.get(key);
    if (meta) list.push(meta);
  }
  return list;
}

/** 报表列：可见字段 → prop/title */
export function resolveOutpatientLogReportColumns(
  keys: readonly OutpatientLogFieldKey[] = OUTPATIENT_LOG_VISIBLE_FIELD_KEYS,
) {
  return resolveOutpatientLogVisibleFields(keys).map((f) => ({
    field: f.reportProp ?? f.key,
    title: f.label,
    align: 'center' as const,
    minWidth: f.minWidth ?? 100,
  }));
}
