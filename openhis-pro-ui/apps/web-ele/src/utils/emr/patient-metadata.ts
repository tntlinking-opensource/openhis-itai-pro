import { isCanvasPayload } from '#/emr-canvas/utils/emr-content';
import { resolvePrintHospitalName } from '#/utils/print/resolve-print-hospital-name';

/** 医生站患者条等传入的片段信息，用于在接口不可用时的本地映射 */
export interface PatientInfoForEmrMetadata {
  name?: string;
  gender?: string;
  age?: string;
  phone?: string;
  /** 医保/费用性质展示（与侧栏 contractDisplay 同口径） */
  insurance?: string;
  medicalRecordNo?: string;
  idCard?: string;
  /** 科室名称（住院就诊科室） */
  deptName?: string;
  /** 病房/病室展示名（页眉 {wardName}；优先 houseName） */
  wardName?: string;
  /** 床位/床号展示（页眉 {bedNo}） */
  bedNo?: string;
}

const FIELD_MAP: {
  fieldKey: string;
  from: (info: PatientInfoForEmrMetadata) => string | undefined;
}[] = [
  { fieldKey: 'patientName', from: (i) => String(i.name ?? '').trim() || undefined },
  { fieldKey: 'gender', from: (i) => i.gender },
  { fieldKey: 'age', from: (i) => i.age },
  { fieldKey: 'phone', from: (i) => String(i.phone ?? '').trim() || undefined },
  {
    fieldKey: 'insuranceName',
    from: (i) => String(i.insurance ?? '').trim() || undefined,
  },
  { fieldKey: 'idCard', from: (i) => i.idCard },
  {
    fieldKey: 'medicalRecordNo',
    from: (i) => (i.medicalRecordNo ? String(i.medicalRecordNo).trim() : undefined),
  },
  {
    fieldKey: 'deptName',
    from: (i) => String(i.deptName ?? '').trim() || undefined,
  },
  {
    fieldKey: 'wardName',
    from: (i) => String(i.wardName ?? '').trim() || undefined,
  },
  {
    fieldKey: 'bedNo',
    from: (i) => String(i.bedNo ?? '').trim() || undefined,
  },
];

/** 患者身份绑定域：存模板须清空；套模板/复用须按当前患者强制覆盖（含可改芯片） */
export const PATIENT_BOUND_FIELD_KEYS: ReadonlySet<string> = new Set([
  'patientName',
  'gender',
  'age',
  'phone',
  'insuranceName',
  'idCard',
  'medicalRecordNo',
  /** 院内病案号（CR*，mrms_case_record.medcasno）；勿与病历号/住院号混用 */
  'medcasno',
  'inpatientNo',
  'deptName',
  'wardName',
  'bedNo',
  // 住院/入院文书页眉常用（metadata_field_def 种子）
  'occupation',
  'ethnicity',
  'maritalStatus',
  'birthPlace',
  'workUnit',
  'admissionDate',
  'admissionDateTime',
  'dischargeDate',
  'lengthOfStayDays',
]);

/**
 * 病历落款时间（时间控件）：保存时写入正文。
 * 查看已有文书不得用当天覆盖；仅空槽（套模板/复用清空后）才预填当天。
 */
export const DOCUMENT_STAMP_FIELD_KEYS: ReadonlySet<string> = new Set([
  'recordTime',
  'talkTime',
  'signDate',
  'patientSignDate',
  'doctorSignDate',
  'printTime',
  'staffSignAt',
  'consultAt',
]);

/**
 * 会话医护落款域：存模板须清空，套模板后按当前登录人/解析结果回填。
 * 医生站 autoApply 为只填空槽，若不清空会一直显示原病历医护姓名。
 */
export const SESSION_ACTOR_FIELD_KEYS: ReadonlySet<string> = new Set([
  'doctorName',
  'recorderName',
  'residentPhysician',
  'applyingPhysician',
]);

/**
 * 会话/时间上下文域：存模板须清空；空值时预填当天日期。
 * visitTime 随就诊刷新；落款时间见 DOCUMENT_STAMP_FIELD_KEYS。
 * 医护姓名见 SESSION_ACTOR_FIELD_KEYS（不可并入本集合，否则会被预填成日期串）。
 */
export const CONTEXT_REFRESH_FIELD_KEYS: ReadonlySet<string> = new Set([
  'visitTime',
  ...DOCUMENT_STAMP_FIELD_KEYS,
]);

/** 门诊病历中西医诊断元数据 fieldKey（与 metadata_field_def 种子对齐） */
export const EMR_DIAGNOSIS_METADATA_FIELD_KEYS = ['tcmDiagnosis', 'westernDiagnosis'] as const;

export type EmrDiagnosisMetadataFieldKey = (typeof EMR_DIAGNOSIS_METADATA_FIELD_KEYS)[number];

/**
 * 门诊病历「处理意见 / 处置」填写控件 conceptId。
 * - treatmentPlan：Canvas 门诊预设「处理意见」
 * - disposal：metadata_field_def「处置」
 * 医嘱自动带入只写空槽，不覆盖医生已写内容。
 */
export const EMR_ADVICE_TREATMENT_PLAN_FIELD_KEY = 'treatmentPlan';
export const EMR_ADVICE_DISPOSAL_FIELD_KEY = 'disposal';
export const EMR_ADVICE_IMPORT_FIELD_KEYS = [
  EMR_ADVICE_TREATMENT_PLAN_FIELD_KEY,
  EMR_ADVICE_DISPOSAL_FIELD_KEY,
] as const;

/**
 * 另存模板时「允许保留元数据值」的例外 fieldKey。
 * 默认空：患者/落款/医护等元数据槽一律清空；主诉、生命体征等普通填写框不受影响。
 * 若某元数据字段也要随模板带走，再往此集合追加（须单独说明）。
 */
export const TEMPLATE_SAVE_KEEP_VALUE_FIELD_KEYS: ReadonlySet<string> = new Set([
  // 目前无例外
]);

/**
 * 另存模板须清空的元数据 fieldKey / conceptId：
 * 患者身份、就诊/落款时间、医护会话域。
 * 不含主诉、生命体征、现病史等普通填写控件。
 */
export function shouldStripMetadataKeyOnSaveAsTemplate(key: string): boolean {
  return (
    PATIENT_BOUND_FIELD_KEYS.has(key) ||
    CONTEXT_REFRESH_FIELD_KEYS.has(key) ||
    SESSION_ACTOR_FIELD_KEYS.has(key)
  );
}

/**
 * 套模板/复用 bake：vals 里有的元数据 key 一律覆盖纸面，不再按字段白名单挑。
 * 落款时间已有值由 apply 内 keepSavedStamp 单独保护（查看已写文书不换当天）。
 * 诊断空槽回填传 forceOverwriteBoundKeys:false，不走强盖。
 */
export function shouldForceOverwriteMetadataKey(_key: string): boolean {
  return true;
}

/** 是否为病历落款时间控件 fieldKey */
export function isDocumentStampMetadataKey(key: string): boolean {
  return DOCUMENT_STAMP_FIELD_KEYS.has(key);
}

/**
 * 编辑器 live 同步用：去掉会话落款域（接诊医生 / 就诊日期 / 签字日期）。
 * 这些只在套模板/复用时 bake 进正文；查看历史或切 Tab 时不得经 metadataValues 互相覆盖。
 */
export function omitDocumentStampMetadataValues(
  vals: Record<string, string>,
): Record<string, string> {
  const out: Record<string, string> = { ...vals };
  for (const key of DOCUMENT_STAMP_FIELD_KEYS) {
    delete out[key];
  }
  delete out.doctorName;
  delete out.visitTime;
  return out;
}

export interface ApplyMetadataValuesOptions {
  /**
   * 为 false 时不强制覆盖（诊断空槽回填：只填空）。
   * 为 true（默认）时：vals 中出现的 key 一律覆盖（套模板/复用）。
   */
  forceOverwriteBoundKeys?: boolean;
  /** 仅写入这些 fieldKey；默认全部命中槽 */
  onlyKeys?: ReadonlySet<string>;
}

/**
 * JSON 深拷贝。
 * 须兼容 Vue reactive Proxy：structuredClone 对 Proxy 会抛 DataCloneError。
 */
function cloneEmrJsonContent(doc: unknown): unknown {
  if (!doc || typeof doc !== 'object') {
    return null;
  }
  try {
    return JSON.parse(JSON.stringify(doc)) as unknown;
  } catch {
    return null;
  }
}

/**
 * 存为模板前清空患者绑定与日期时间上下文元数据 value，
 * 避免把原患者信息或旧就诊/签字日期写入模板库。
 * （套模板/复用前的局部清空；另存模板请用 stripAllFillableValuesFromContentJson）
 */
export function stripPatientBoundMetadataFromContentJson(doc: unknown): unknown {
  return stripMetadataKeysFromContentJson(doc, (key) =>
    shouldStripMetadataKeyOnSaveAsTemplate(key),
  );
}

/**
 * 另存模板：清空元数据控件值，保留普通填写框内容（主诉、生命体征、现病史等）。
 * 元数据范围见 shouldStripMetadataKeyOnSaveAsTemplate；例外见 TEMPLATE_SAVE_KEEP_VALUE_FIELD_KEYS。
 * 引用时患者/落款再按当前就诊 bake。
 */
export function stripAllFillableValuesFromContentJson(doc: unknown): unknown {
  const keep = TEMPLATE_SAVE_KEEP_VALUE_FIELD_KEYS;
  return stripMetadataKeysFromContentJson(
    doc,
    (key) => shouldStripMetadataKeyOnSaveAsTemplate(key) && !keep.has(key),
  );
}

/** 复用病历前清空落款时间，使新文书按当天预填，不沿用源文书记录时间 */
export function stripDocumentStampMetadataFromContentJson(doc: unknown): unknown {
  return stripMetadataKeysFromContentJson(doc, (key) => isDocumentStampMetadataKey(key));
}

/**
 * 门诊病历套模板/复用前清空会话落款域：
 * 接诊医生、就诊日期、签字/记录时间。
 * 清空后由当前登录人、本次就诊日期与当天重新写入，不沿用模板或历史文书。
 */
export function stripOutpatientSignoffMetadataFromContentJson(doc: unknown): unknown {
  return stripMetadataKeysFromContentJson(
    doc,
    (key) =>
      key === 'doctorName' || key === 'visitTime' || isDocumentStampMetadataKey(key),
  );
}

/**
 * 套模板/复用前清空中西医诊断槽。
 * 历史/模板常已有诊断文案；不清空则 readonlyOnly bake 与空槽回填都不会写入本次就诊诊断。
 */
export function stripDiagnosisMetadataFromContentJson(doc: unknown): unknown {
  const diagnosisKeys = new Set<string>(EMR_DIAGNOSIS_METADATA_FIELD_KEYS);
  return stripMetadataKeysFromContentJson(doc, (key) => diagnosisKeys.has(key));
}

/** 清空单个 Canvas 控件已填值（保留 type/conceptId/placeholder 等结构） */
function clearCanvasControlValue(ctrl: Record<string, unknown>) {
  ctrl.value = null;
  // 下拉/单选/多选：已选 code 也清掉，否则打开模板仍显旧选项
  if ('code' in ctrl) {
    ctrl.code = null;
  }
}

/** Canvas 控件：按 conceptId 清空 value（套模板/复用落款前用） */
function stripCanvasControlMetadata(
  root: unknown,
  shouldStrip: (key: string) => boolean,
) {
  const visit = (node: unknown) => {
    if (!node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const child of node) visit(child);
      return;
    }
    const rec = node as Record<string, unknown>;
    const control = rec.control;
    if (control && typeof control === 'object' && !Array.isArray(control)) {
      const ctrl = control as Record<string, unknown>;
      // getValue 压缩后 conceptId 在 control；个别存量写在元素根上
      const key = String(ctrl.conceptId ?? rec.conceptId ?? '').trim();
      if (key && shouldStrip(key)) {
        clearCanvasControlValue(ctrl);
      }
    }
    for (const child of Object.values(rec)) {
      if (child && typeof child === 'object') visit(child);
    }
  };
  visit(root);
}

/** 按 conceptId 谓词清空可填元数据 value（仅 Canvas 信封） */
function stripMetadataKeysFromContentJson(
  doc: unknown,
  shouldStrip: (key: string) => boolean,
): unknown {
  const root = cloneEmrJsonContent(doc);
  if (!isCanvasPayload(root)) {
    return doc;
  }
  stripCanvasControlMetadata(root, shouldStrip);
  return root;
}

/**
 * 将患者条信息映射为 fieldKey → 值（仅作接口失败或未接 EMR 解析时的补充，不含演示假数据）。
 */
export function buildMetadataValuesFromPatientInfo(
  info: null | PatientInfoForEmrMetadata | undefined,
): Record<string, string> {
  if (!info) return ensureContextDateMetadataDefaults({});
  const out: Record<string, string> = {};
  for (const { fieldKey, from } of FIELD_MAP) {
    const v = from(info);
    if (v !== undefined && v !== '') {
      out[fieldKey] = v;
    }
  }
  // 页眉模板常用 {inpatientNo}；患者条本地映射是 medicalRecordNo（就诊流水号）
  if (out.medicalRecordNo && !out.inpatientNo) {
    out.inpatientNo = out.medicalRecordNo;
  }
  return ensureContextDateMetadataDefaults(out);
}

/**
 * 合并服务端解析值与患者条本地映射：服务端非空优先，空串不覆盖本地已有值。
 */
export function mergeEmrMetadataValues(
  local: Record<string, string>,
  server: Record<string, string>,
): Record<string, string> {
  const out: Record<string, string> = { ...local };
  for (const [key, raw] of Object.entries(server)) {
    const v = String(raw ?? '').trim();
    if (v) {
      out[key] = String(raw).trim();
    } else if (!(key in out)) {
      out[key] = '';
    }
  }
  if (out.medicalRecordNo && !out.inpatientNo) {
    out.inpatientNo = out.medicalRecordNo;
  }
  return ensureContextDateMetadataDefaults(out);
}

/** Canvas 页眉用 hospitalName；兼容别名 orgName；空则登录选院 */
function fillHospitalMetadataAliases(out: Record<string, string>) {
  const hospital =
    String(out.hospitalName ?? '').trim() ||
    String(out.orgName ?? '').trim() ||
    resolvePrintHospitalName().trim();
  if (!hospital) return;
  if (!String(out.hospitalName ?? '').trim()) {
    out.hospitalName = hospital;
  }
  if (!String(out.orgName ?? '').trim()) {
    out.orgName = hospital;
  }
}

/** 补齐日期时间上下文默认值（接口未返回时用当天，避免界面空 `[]`） */
export function ensureContextDateMetadataDefaults(
  vals: Record<string, string>,
  now: Date = new Date(),
): Record<string, string> {
  const out = { ...vals };
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  // date 控件只认 YYYY-MM-DD；带时刻的字符串会导致 type=date 空白仍显 []
  const dateOnly = `${y}-${m}-${d}`;

  for (const key of CONTEXT_REFRESH_FIELD_KEYS) {
    if (String(out[key] ?? '').trim()) continue;
    out[key] = dateOnly;
  }
  fillHospitalMetadataAliases(out);
  return out;
}

function canvasControlText(control: Record<string, unknown>): string {
  const raw = control.value;
  if (Array.isArray(raw)) {
    return raw
      .map((item) => {
        if (typeof item === 'string') return item;
        if (item && typeof item === 'object' && 'value' in item) {
          return String((item as { value?: unknown }).value ?? '');
        }
        return '';
      })
      .join('')
      .trim();
  }
  if (typeof raw === 'string') return raw.trim();
  return '';
}

/**
 * 带入元数据时的字号：跟纸面槽走，缺省小四(16)=编辑器 defaultSize。
 * 旧逻辑缺省写成 14（五号），空槽看着是小四、一带值就变五号；槽上已写过 size 的才不变——所以「不是所有都变」。
 */
function resolveMetadataValueSize(
  el: Record<string, unknown>,
  ctrl: Record<string, unknown>,
): number {
  if (typeof ctrl.size === 'number') return ctrl.size;
  if (typeof el.size === 'number') return el.size;
  const existing = ctrl.value;
  if (Array.isArray(existing)) {
    for (const node of existing) {
      if (node && typeof node === 'object' && typeof (node as { size?: unknown }).size === 'number') {
        return (node as { size: number }).size;
      }
    }
  }
  return 16;
}

/** Canvas 控件：按 conceptId 写入，页眉和正文同名字段都会带上 */
function applyCanvasControlMetadata(
  root: unknown,
  vals: Record<string, string>,
  readonlyOnly: boolean,
  options?: ApplyMetadataValuesOptions,
) {
  const onlyKeys = options?.onlyKeys;
  const allowForceOverwrite = options?.forceOverwriteBoundKeys !== false;

  const visit = (node: unknown) => {
    if (!node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const child of node) visit(child);
      return;
    }
    const rec = node as Record<string, unknown>;
    const control = rec.control;
    if (control && typeof control === 'object' && !Array.isArray(control)) {
      const ctrl = control as Record<string, unknown>;
      const key = String(ctrl.conceptId ?? rec.conceptId ?? '').trim();
      if (key && (!onlyKeys || onlyKeys.has(key))) {
        const nextVal = vals[key] ?? '';
        const skipEmptyOnlyKey = Boolean(onlyKeys) && !String(nextVal).trim();
        if (!skipEmptyOnlyKey && String(nextVal).trim()) {
          const cur = canvasControlText(ctrl);
          const forceOverwrite =
            allowForceOverwrite && Boolean(key && shouldForceOverwriteMetadataKey(key));
          const keepSavedStamp = isDocumentStampMetadataKey(key) && Boolean(cur);
          if (!keepSavedStamp && (forceOverwrite || !readonlyOnly || !cur)) {
            if (cur !== String(nextVal)) {
              ctrl.value = [
                {
                  value: String(nextVal),
                  type: 'text',
                  size: resolveMetadataValueSize(rec, ctrl),
                  highlight: typeof ctrl.highlight === 'string' ? ctrl.highlight : '#f0f8ff',
                },
              ];
            }
          }
        }
      }
    }
    for (const child of Object.values(rec)) {
      if (child && typeof child === 'object') visit(child);
    }
  };

  visit(root);
}

/**
 * 将元数据写入模板/文书 JSON（套模板/复用预填，避免编辑器 watch 竞态导致首屏空白）。
 * @param readonlyOnly 为 true 时：可改域仅空槽预填；为 false 时 vals 中非空值一律覆盖
 * （套模板/复用应传 false：当前患者元数据直接盖原内容；落款时间已有值仍不盖）
 */
export function applyMetadataValuesToContentJson(
  doc: unknown,
  vals: Record<string, string>,
  readonlyOnly = true,
  options?: ApplyMetadataValuesOptions,
): unknown {
  const cloned = cloneEmrJsonContent(doc);
  if (!isCanvasPayload(cloned)) {
    return doc;
  }
  applyCanvasControlMetadata(cloned, vals, readonlyOnly, options);
  return cloned;
}

/** 仅把已开立中/西医诊断写入对应空槽，不覆盖医生已填写内容、不改日期/患者域 */
export function applyDiagnosisMetadataToContentJson(
  doc: unknown,
  vals: Record<string, string>,
): unknown {
  return applyMetadataValuesToContentJson(doc, vals, true, {
    forceOverwriteBoundKeys: false,
    onlyKeys: new Set(EMR_DIAGNOSIS_METADATA_FIELD_KEYS),
  });
}

/** 将医嘱纯文本写入「处理意见 / 处置」空槽（不覆盖已有内容） */
export function applyAdviceTreatmentPlanToContentJson(
  doc: unknown,
  treatmentPlanText: string,
): unknown {
  const text = String(treatmentPlanText ?? '').trim();
  if (!text) return doc;
  const vals: Record<string, string> = {};
  for (const key of EMR_ADVICE_IMPORT_FIELD_KEYS) {
    vals[key] = text;
  }
  return applyMetadataValuesToContentJson(doc, vals, true, {
    forceOverwriteBoundKeys: false,
    onlyKeys: new Set(EMR_ADVICE_IMPORT_FIELD_KEYS),
  });
}

/** 应用模版到编辑器时由业务传入（供父组件 / 右侧列表回调使用） */
export interface ApplyEmrTemplatePayload {
  /** 模版 JSON（Canvas 信封）；null/undefined 表示仅切换模式或更新元数据 */
  content?: unknown;
  /** 覆盖当前就诊元数据 */
  metadataValues?: Record<string, string>;
}
