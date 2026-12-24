import type { ServiceApplyKind } from './service-apply.types';

/** 申请单选品目录表名 */
export const SERVICE_APPLY_ACTIVITY_TABLE = 'wkf_activity_definition';

/** 检查行明细：身体部位 */
export const SERVICE_APPLY_BODY_STRUCTURE_TABLE = 'dia_body_structure';

/** 检验行明细：样本定义 */
export const SERVICE_APPLY_SPECIMEN_TABLE = 'adm_specimen_definition';

/** 签发批次：诊疗定义表名（与列表/暂存锚点一致） */
export const SERVICE_APPLY_SIGN_PRODUCT_TABLE = 'wkf_activity_definition';

/** 申请单类别 code：检验 PROOF/22、检查 TEST/23、治疗 TREATMENT/21 */
export const SERVICE_APPLY_CATEGORY_BY_KIND: Record<ServiceApplyKind, string> = {
  lab: 'PROOF',
  exam: 'TEST',
  treatment: 'TREATMENT',
};

/** 申请单类型短文案 */
export const SERVICE_APPLY_KIND_LABEL: Record<ServiceApplyKind, string> = {
  lab: '检验',
  exam: '检查',
  treatment: '治疗',
};

/** 目录分页默认页大小 */
export const SERVICE_APPLY_CATALOG_PAGE_SIZE = 50;

/** 检查部位 / 检验样本 / 治疗部位均选填 */
export function isServiceApplyDetailRequired(_kind: ServiceApplyKind): boolean {
  return false;
}

/** 住院申请单行：临时医嘱 */
export const SERVICE_APPLY_THERAPY_TEMPORARY = 'TEMPORARY';

/** 住院申请单行：长期医嘱 */
export const SERVICE_APPLY_THERAPY_LONG_TERM = 'LONG_TERM';

/**
 * 规范化申请单行治疗类型：仅识别长期，其余回落临时。
 *
 * @param raw 行上 therapyTypeCode
 */
export function resolveServiceApplyLineTherapyTypeCode(
  raw: null | string | undefined,
): string {
  const code = String(raw ?? '')
    .trim()
    .toUpperCase();
  if (code === SERVICE_APPLY_THERAPY_LONG_TERM) {
    return SERVICE_APPLY_THERAPY_LONG_TERM;
  }
  return SERVICE_APPLY_THERAPY_TEMPORARY;
}

/**
 * 当前行是否按长期医嘱开立（用 code，不用展示文案）。
 *
 * @param raw 行上 therapyTypeCode
 */
export function isServiceApplyLongTermLine(raw: null | string | undefined): boolean {
  return resolveServiceApplyLineTherapyTypeCode(raw) === SERVICE_APPLY_THERAPY_LONG_TERM;
}
