import {
  SERVICE_CATEGORY_PROOF,
  SERVICE_CATEGORY_TEST,
  SERVICE_CATEGORY_TREATMENT,
} from '#/utils/print/constants/service-request-category-codes';

/**
 * 开立医嘱选品目录额外排除的诊疗 category_code。
 *
 * 产品默认空：检验/检查/治疗可在医嘱下拉与申请单两边开立（住院等仍用本常量）。
 * 门诊医生站强制申请单通道请用 `OUTPATIENT_ADVICE_CATALOG_EXCLUDE_SERVICE_APPLY_CATEGORY_CODES`。
 *
 * 申请单选品请勿传本列表（与 categoryEnum 自相矛盾会搜空）。
 * 注意：本常量须以 `#/views/.../advice-catalog-exclude-service-apply-categories.config` 导入，
 * 相对路径不走院点 override。
 */
export const ADVICE_CATALOG_EXCLUDE_SERVICE_APPLY_CATEGORY_CODES: readonly string[] = [];

/**
 * 门诊医生站：检查/检验/治疗仅允许申请单通道，医嘱目录下拉排除对应类目。
 * 含数字码与枚举码，兼容目录筛选两侧取值。
 */
export const OUTPATIENT_ADVICE_CATALOG_EXCLUDE_SERVICE_APPLY_CATEGORY_CODES: readonly string[] = [
  SERVICE_CATEGORY_TREATMENT,
  SERVICE_CATEGORY_PROOF,
  SERVICE_CATEGORY_TEST,
  'PROOF',
  'TEST',
  'TREATMENT',
];
