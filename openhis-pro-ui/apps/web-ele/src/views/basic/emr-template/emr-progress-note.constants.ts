/** 病程记录文书类型编码 */
export const EMR_DOCUMENT_TYPE_PROGRESS_NOTE = 'PROGRESS_NOTE';

/** 部分院点/旧数据把首次病程单独建成类型 */
export const EMR_DOCUMENT_TYPE_FIRST_PROGRESS_NOTE = 'FIRST_PROGRESS_NOTE';

const PROGRESS_NOTE_TYPE_CODES = new Set([
  EMR_DOCUMENT_TYPE_PROGRESS_NOTE,
  EMR_DOCUMENT_TYPE_FIRST_PROGRESS_NOTE,
]);

/** 文书类型码是否按「病程记录」处理（同份文书追加，不新建第二份） */
export function isProgressNoteTypeCode(code?: string | null): boolean {
  return PROGRESS_NOTE_TYPE_CODES.has(String(code ?? '').trim().toUpperCase());
}

/** 夹名/类型名是否是病程（手工类型码不是 PROGRESS_NOTE 时也能认出来） */
export function isProgressNoteTypeName(name?: string | null): boolean {
  const v = String(name ?? '').trim();
  if (!v) return false;
  return v === '病程记录' || v === '首次病程' || v.includes('病程记录');
}

/** 已写文书是否按病程处理 */
export function isProgressNoteDocument(doc?: {
  documentTypeCode?: string | null;
  documentTypeName?: string | null;
} | null): boolean {
  if (!doc) return false;
  return (
    isProgressNoteTypeCode(doc.documentTypeCode) ||
    isProgressNoteTypeName(doc.documentTypeName)
  );
}

/** 首次病程模板编码（同就诊唯一） */
export const EMR_TEMPLATE_CODE_FIRST_PROGRESS = 'PN_FIRST';

/** 日常病程模板编码（同份病程里追加日常段） */
export const EMR_TEMPLATE_CODE_DAILY_PROGRESS = 'PN_DAILY';

/** 上级医师查房模板编码 */
export const EMR_TEMPLATE_CODE_SENIOR_PROGRESS = 'PN_SENIOR';

/** 主治医生查房模板编码 */
export const EMR_TEMPLATE_CODE_ATTENDING_PROGRESS = 'PN_ATTENDING';

/** 科主任查房模板编码 */
export const EMR_TEMPLATE_CODE_DIRECTOR_PROGRESS = 'PN_DIRECTOR';

/** 交接班记录模板编码 */
export const EMR_TEMPLATE_CODE_HANDOVER_PROGRESS = 'PN_HANDOVER';

/** 平台预制病程模板编码前缀（PN_FIRST / PN_DAILY / PN_ATTENDING / PN_DIRECTOR / PN_SENIOR / PN_HANDOVER） */
const PRESET_PROGRESS_TEMPLATE_CODE_PREFIX = 'PN_';

/** 是否为平台预制病程模板：禁止删除、禁止改编码，名称和正文可改 */
export function isPresetProgressTemplateCode(code?: string | null): boolean {
  const v = String(code ?? '').trim().toUpperCase();
  return v.startsWith(PRESET_PROGRESS_TEMPLATE_CODE_PREFIX);
}

/**
 * 画布标题记号：侧栏只认带这个 conceptId 的标题为病程段。
 * 不是元数据 fieldKey，也不落库字段。
 */
export const EMR_PROGRESS_ENTRY_TITLE_CONCEPT_ID = 'pn-entry';
