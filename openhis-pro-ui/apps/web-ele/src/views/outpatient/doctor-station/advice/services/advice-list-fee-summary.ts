import type { AdviceRowItem } from './advice.types';

import { decimalAdd } from '#/utils/format/decimal-util';

import { formatUnitPriceYuan } from './advice-format';
import { parseAdviceLineAmountYuan, shouldIncludeAdviceRowInFeeSum } from './advice-list';

/** 西药 medication_category_code */
export const FEE_BUCKET_WESTERN_CODE = '2';
/** 中成药 medication_category_code */
export const FEE_BUCKET_PATENT_CODE = '1';

/** 检验目录类目（短码 + 术语码） */
const LAB_CATEGORY_CODES = new Set(['22', 'PROOF']);
/** 检查目录类目 */
const EXAM_CATEGORY_CODES = new Set(['23', 'TEST']);
/** 治疗目录类目 */
const TREATMENT_CATEGORY_CODES = new Set(['21', 'TREATMENT']);

/**
 * 吸底费用条展示分桶（金额元，展示两位）。
 * 门诊底栏只展四项：药品 / 耗材 / 诊疗 / 总费用。
 */
export interface AdviceListFeeSummary {
  /** 西药 + 中成药 */
  medication: string;
  device: string;
  /** 检查 + 检验 + 治疗 */
  clinical: string;
  total: string;
}

/** 内部分类键（汇总后再并入展示桶） */
type AdviceFeeFineBucketKey =
  | 'western'
  | 'patent'
  | 'device'
  | 'exam'
  | 'lab'
  | 'treatment';

/** 空桶：各类常显 0.00 */
export function createEmptyAdviceListFeeSummary(): AdviceListFeeSummary {
  const zero = formatUnitPriceYuan(0);
  return {
    medication: zero,
    device: zero,
    clinical: zero,
    total: zero,
  };
}

/**
 * 解析行所属细分类；无法归入六类时仅计入总费用。
 * 优先 catalogCategoryCode / resourceType code，禁止用展示文案分支。
 */
export function resolveAdviceFeeBucket(
  row: Pick<AdviceRowItem, 'catalogCategoryCode' | 'resourceType'>,
): 'other' | AdviceFeeFineBucketKey {
  const catRaw = String(row.catalogCategoryCode ?? '').trim();
  const cat = catRaw.toUpperCase();
  const resource = String(row.resourceType ?? '')
    .trim()
    .toUpperCase();

  if (resource === 'DEVICE' || catRaw === '11') {
    return 'device';
  }
  if (LAB_CATEGORY_CODES.has(cat)) {
    return 'lab';
  }
  if (EXAM_CATEGORY_CODES.has(cat)) {
    return 'exam';
  }
  if (TREATMENT_CATEGORY_CODES.has(cat)) {
    return 'treatment';
  }
  if (
    resource === 'MEDICATION' ||
    catRaw === FEE_BUCKET_WESTERN_CODE ||
    catRaw === FEE_BUCKET_PATENT_CODE
  ) {
    if (catRaw === FEE_BUCKET_PATENT_CODE) {
      return 'patent';
    }
    // 中草药(4)不进分项，只进总费用
    if (catRaw === '4') {
      return 'other';
    }
    return 'western';
  }
  if (resource === 'SERVICE') {
    return 'other';
  }
  return 'other';
}

/**
 * 按药品 / 耗材 / 诊疗 + 总费用汇总列表金额（成组行按合并后金额计一次；已退费/编辑虚拟行不进合计）。
 */
export function sumAdviceListFeeSummary(rows: readonly AdviceRowItem[]): AdviceListFeeSummary {
  const fine: Record<AdviceFeeFineBucketKey, number> = {
    western: 0,
    patent: 0,
    device: 0,
    exam: 0,
    lab: 0,
    treatment: 0,
  };
  let total = 0;

  for (const row of rows) {
    if (!shouldIncludeAdviceRowInFeeSum(row)) continue;
    const amount = parseAdviceLineAmountYuan(row.lineTotalAmount);
    total = decimalAdd(total, amount);
    const bucket = resolveAdviceFeeBucket(row);
    if (bucket === 'other') continue;
    fine[bucket] = decimalAdd(fine[bucket], amount);
  }

  const medication = decimalAdd(fine.western, fine.patent);
  const clinical = decimalAdd(decimalAdd(fine.exam, fine.lab), fine.treatment);

  return {
    medication: formatUnitPriceYuan(medication),
    device: formatUnitPriceYuan(fine.device),
    clinical: formatUnitPriceYuan(clinical),
    total: formatUnitPriceYuan(total),
  };
}
