/**
 * 经营概览 → 费用明细报表跳转：路径与 query 与 AS-RPT-008/009 筛选项对齐。
 */
import type { LocationQueryRaw } from 'vue-router';

import type { WorkbenchOpsScope } from './workbench-ops-charts.types';

import {
  PRESENTATION_MODE_SUMMARY,
  SUMMARY_DIMENSION_DEPARTMENT,
  SUMMARY_DIMENSION_FEE_CATEGORY,
  SUMMARY_DIMENSION_PATIENT,
} from '#/api/report/fee-detail';

/** 门诊费用明细菜单路径。 */
export const FEE_DETAIL_OUTPATIENT_PATH = '/report/fee-detail/outpatient';
/** 住院费用明细菜单路径。 */
export const FEE_DETAIL_INPATIENT_PATH = '/report/fee-detail/inpatient';

/** 人次：汇总 + 按科室（数量列=结算人次）。 */
export const OPS_NAV_VOLUME = 'volume' as const;
/** 收入：汇总 + 按患者（售价合计）。 */
export const OPS_NAV_INCOME = 'income' as const;
/** 构成：汇总 + 按费用大类。 */
export const OPS_NAV_COMPOSITION = 'composition' as const;

export type WorkbenchOpsNavKind =
  | typeof OPS_NAV_COMPOSITION
  | typeof OPS_NAV_INCOME
  | typeof OPS_NAV_VOLUME;

export interface WorkbenchOpsFeeDetailNavInput {
  scope: WorkbenchOpsScope;
  kind: WorkbenchOpsNavKind;
  /** 查询日起（YYYY-MM-DD）。 */
  dateFrom?: string;
  /** 查询日止（YYYY-MM-DD）。 */
  dateTo?: string;
  /** 构成切片费用大类 code；空=全部大类。 */
  feeCategoryCode?: string;
}

/**
 * 按门住解析费用明细路径。
 *
 * @param scope 工作台门诊/住院
 */
export function resolveFeeDetailPath(scope: WorkbenchOpsScope): string {
  if (scope === 'inpatient') {
    return FEE_DETAIL_INPATIENT_PATH;
  }
  return FEE_DETAIL_OUTPATIENT_PATH;
}

/**
 * 按概览图块解析汇总维。
 *
 * @param kind 人次 / 收入 / 构成
 */
export function resolveOpsNavSummaryDimension(kind: WorkbenchOpsNavKind): string {
  if (kind === OPS_NAV_VOLUME) {
    return SUMMARY_DIMENSION_DEPARTMENT;
  }
  if (kind === OPS_NAV_COMPOSITION) {
    return SUMMARY_DIMENSION_FEE_CATEGORY;
  }
  return SUMMARY_DIMENSION_PATIENT;
}

/**
 * 组装费用明细路由 query（日期 + 汇总 Tab + 维度 + 可选大类）。
 *
 * @param input 跳转条件
 */
export function buildFeeDetailNavQuery(
  input: WorkbenchOpsFeeDetailNavInput,
): LocationQueryRaw {
  const query: LocationQueryRaw = {
    presentationMode: PRESENTATION_MODE_SUMMARY,
    summaryDimension: resolveOpsNavSummaryDimension(input.kind),
  };
  const dateFrom = String(input.dateFrom ?? '').trim();
  const dateTo = String(input.dateTo ?? '').trim();
  // 有起日才写入，避免空串覆盖报表默认窗
  if (dateFrom) {
    query.dateFrom = dateFrom;
  }
  if (dateTo) {
    query.dateTo = dateTo;
  }
  const feeCategoryCode = String(input.feeCategoryCode ?? '').trim();
  // 点构成扇区时只带该大类
  if (feeCategoryCode) {
    query.feeCategoryCodes = feeCategoryCode;
  }
  return query;
}
