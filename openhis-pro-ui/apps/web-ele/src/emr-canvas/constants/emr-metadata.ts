/** 可绑定系统字段（conceptId 与模版 meta() 对齐） */
export interface EmrMetadataField {
  fieldKey: string;
  label: string;
  /** 侧栏分组标题（患者 / 就诊 / 医护…）；接口字段按 valueSource 映射 */
  group: string;
  /** false = 只读槽，随患者信息刷新 */
  editable?: boolean;
  /** 取值来源（与 MetadataValueSource 对齐） */
  valueSource?: string;
  dataType?: string;
  /** 纸面控件：text / date / datetime / select / multi_select */
  controlType?: string;
  required?: boolean;
  allowDelete?: boolean;
  options?: Array<{ code?: string; label?: string; [key: string]: unknown }>;
  /** 日期/日期时间展示格式，插入 DATE 控件时作为 dateFormat */
  formatPattern?: string;
}

/** 侧栏拖入纸面时的 dataTransfer MIME（同页 DnD 可保留自定义类型） */
export const EMR_META_DRAG_MIME = 'application/x-zxplat-emr-metadata';

/** 拖拽载荷：插入槽所需字段（含控件类型，避免拖入仍落成文本） */
export interface EmrMetaDragPayload {
  fieldKey: string;
  label: string;
  editable: boolean;
  required?: boolean;
  allowDelete?: boolean;
  controlType?: string;
  formatPattern?: string;
  options?: Array<{ code?: string; label?: string; [key: string]: unknown }>;
}

/** 写入芯片 dragstart 的 dataTransfer */
export function writeEmrMetaDragData(dt: DataTransfer, field: EmrMetadataField) {
  const payload: EmrMetaDragPayload = {
    fieldKey: field.fieldKey,
    label: field.label,
    editable: field.editable === true,
    required: field.required === true,
    allowDelete: field.allowDelete !== false,
    controlType: field.controlType,
    formatPattern: field.formatPattern,
    options: field.options,
  };
  dt.effectAllowed = 'copy';
  dt.setData(EMR_META_DRAG_MIME, JSON.stringify(payload));
  // 仅作拖影文案；落点由 override.drop 按 MIME 插控件，勿当纯文本插入
  dt.setData('text/plain', field.label);
}

/** 从 drop 事件解析元数据载荷；非本侧栏拖入返回 null */
export function parseEmrMetaDragPayload(evt: DragEvent): EmrMetaDragPayload | null {
  const raw = evt.dataTransfer?.getData(EMR_META_DRAG_MIME);
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as Partial<EmrMetaDragPayload>;
    const fieldKey = String(parsed.fieldKey ?? '').trim();
    if (!fieldKey) return null;
    return {
      fieldKey,
      label: String(parsed.label ?? '').trim() || fieldKey,
      editable: parsed.editable === true,
      required: parsed.required === true,
      allowDelete: parsed.allowDelete !== false,
      controlType: String(parsed.controlType ?? '').trim() || undefined,
      formatPattern: String(parsed.formatPattern ?? '').trim() || undefined,
      options: Array.isArray(parsed.options) ? parsed.options : undefined,
    };
  } catch {
    return null;
  }
}

/** valueSource → 侧栏分组（与元数据维护页文案对齐，便于插入时找字段） */
export const EMR_METADATA_GROUP_BY_SOURCE: Record<string, string> = {
  PATIENT: '患者',
  ENCOUNTER: '就诊',
  ADMISSION: '就诊',
  INSURANCE: '就诊',
  DEPT: '就诊',
  WARD: '就诊',
  ORG: '机构',
  PRACTITIONER: '医护',
  USER: '医护',
  USER_DEPT: '医护',
  DIAGNOSIS: '诊断',
  ALLERGY: '临床摘要',
  VITAL_SIGN: '临床摘要',
  LAB_SUMMARY: '临床摘要',
  EXAM_SUMMARY: '临床摘要',
  DOCUMENT: '文书',
  TEMPLATE: '文书',
  VERSION: '文书',
  SYSTEM: '系统',
  SETTING: '系统',
  CONST: '手工',
  MANUAL: '手工',
  DICT: '其它',
  READ_MODEL: '其它',
  EXPR: '其它',
  FIELD_REF: '其它',
  HTTP_API: '其它',
  REQUEST: '其它',
};

/**
 * 4701 fieldKey 前缀 → 侧栏分组。
 * 节点归属走分组，label 只用临床短名，禁止再写「入院·疾病史」。
 */
export const EMR_4701_NODE_GROUP: Record<string, string> = {
  adminfo: '入院',
  diseinfo: '诊断上报',
  coursrinfo: '病程',
  oprninfo: '手术',
  rescinfo: '抢救',
  dieinfo: '死亡',
  dscginfo: '出院',
};

/** 侧栏分组展示顺序 */
export const EMR_METADATA_GROUP_ORDER: string[] = [
  '患者',
  '就诊',
  '医护',
  '诊断',
  '临床摘要',
  '机构',
  '文书',
  '系统',
  '入院',
  '诊断上报',
  '病程',
  '手术',
  '抢救',
  '死亡',
  '出院',
  '手工',
  '其它',
];

/** 将 valueSource / 4701 前缀映射为侧栏分组名 */
export function resolveEmrMetadataGroup(
  valueSource?: string,
  fieldKey?: string,
): string {
  const key = String(fieldKey ?? '').trim();
  const m = key.match(
    /^(adminfo|diseinfo|coursrinfo|oprninfo|rescinfo|dieinfo|dscginfo)_/,
  );
  if (m) {
    return EMR_4701_NODE_GROUP[m[1]!] ?? '其它';
  }
  const src = String(valueSource ?? '').trim().toUpperCase();
  if (!src) return '其它';
  return EMR_METADATA_GROUP_BY_SOURCE[src] ?? '其它';
}

/** 接口不可用时的本地兜底目录（与早期种子字段对齐） */
export const EMR_METADATA_FIELDS: EmrMetadataField[] = [
  { fieldKey: 'patientName', label: '患者姓名', group: '患者', editable: false },
  { fieldKey: 'gender', label: '性别', group: '患者', editable: false },
  { fieldKey: 'age', label: '年龄', group: '患者', editable: false },
  { fieldKey: 'idCard', label: '身份证号', group: '患者', editable: false },
  { fieldKey: 'phone', label: '联系电话', group: '患者', editable: false },
  { fieldKey: 'insuranceName', label: '医保', group: '就诊', editable: false },
  { fieldKey: 'medicalRecordNo', label: '病历号', group: '就诊', editable: false },
  { fieldKey: 'medcasno', label: '病案号', group: '就诊', editable: false },
  { fieldKey: 'inpatientNo', label: '住院号', group: '就诊', editable: false },
  { fieldKey: 'deptName', label: '科室', group: '就诊', editable: false },
  { fieldKey: 'wardName', label: '病房', group: '就诊', editable: false },
  { fieldKey: 'bedNo', label: '床号', group: '就诊', editable: false },
  { fieldKey: 'visitTime', label: '就诊时间', group: '就诊', editable: false },
  { fieldKey: 'doctorName', label: '接诊医生', group: '医护', editable: true },
  { fieldKey: 'recorderName', label: '记录人', group: '医护', editable: false },
  { fieldKey: 'hospitalName', label: '医院名称', group: '机构', editable: false },
];

/** 实验室演示患者（联调前本地带入） */
export const DEMO_PATIENT_METADATA: Record<string, string> = {
  patientName: '张三',
  gender: '男',
  age: '45',
  idCard: '110101198001011234',
  phone: '13800138000',
  medicalRecordNo: 'MZ20261005001',
  medcasno: 'CR20261005001',
  inpatientNo: 'ZY20261005001',
  deptName: '骨科门诊',
  wardName: '',
  bedNo: '',
  visitTime: '2026-10-05 09:30',
  doctorName: '李医生',
  hospitalName: '示例医院',
  insuranceName: '市医保',
};
