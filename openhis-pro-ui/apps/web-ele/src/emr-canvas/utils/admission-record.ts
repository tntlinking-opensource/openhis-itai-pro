/** 入院记录文书识别：套病程时从本就诊入院记录带主诉 */

export const EMR_DOCUMENT_TYPE_NAME_ADMISSION = '入院记录';

export const EMR_CHIEF_COMPLAINT_CONCEPT_ID = 'chiefComplaint';

export interface AdmissionRecordLike {
  title?: string | null;
  documentTypeName?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

/** 文书类型或标题是入院记录（含 24 小时入院记录） */
export function isAdmissionRecordDocument(
  doc?: AdmissionRecordLike | null,
): boolean {
  if (!doc) return false;
  const typeName = String(doc.documentTypeName ?? '').trim();
  const title = String(doc.title ?? '').trim();
  if (typeName === EMR_DOCUMENT_TYPE_NAME_ADMISSION) return true;
  return title === EMR_DOCUMENT_TYPE_NAME_ADMISSION || title.includes('入院记录');
}

/** 正式入院记录优先于 24 小时入院；同档取最近更新 */
export function pickLatestAdmissionRecord<T extends AdmissionRecordLike>(
  docs: T[],
): T | undefined {
  const rows = docs.filter((doc) => isAdmissionRecordDocument(doc));
  if (rows.length === 0) return undefined;
  const preferred = rows.filter((doc) => {
    const title = String(doc.title ?? '').trim();
    return !title.includes('24小时') && !title.includes('24 小时');
  });
  const pool = preferred.length > 0 ? preferred : rows;
  return [...pool].sort((a, b) => admissionRecency(b) - admissionRecency(a))[0];
}

/** 用更新时间，没有则用创建时间 */
function admissionRecency(doc: AdmissionRecordLike): number {
  return Date.parse(doc.updatedAt ?? '') || Date.parse(doc.createdAt ?? '') || 0;
}
