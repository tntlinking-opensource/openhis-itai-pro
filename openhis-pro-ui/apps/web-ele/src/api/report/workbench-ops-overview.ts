/**
 * 工作台经营概览 — POST /api/app/workbenchOpsOverview/{methodName}
 *
 * 口径对齐费用明细：结算人次 / 售价合计 / FEE_CATEGORY 构成；金额单位元。
 * 日窗由前端传入 dateFrom/dateTo，后端不计算默认近 N 日。
 */
import { reportPost } from '#/constants/report-request-timeout';

const BASE = '/workbenchOpsOverview';

/** 就诊范围：门诊。 */
export const WORKBENCH_OPS_SCOPE_OUTPATIENT = 'OUTPATIENT' as const;
/** 就诊范围：住院。 */
export const WORKBENCH_OPS_SCOPE_INPATIENT = 'INPATIENT' as const;

/**
 * 与后端 QuerySupport 安全闸对齐：闭区间最长自然日数。
 * 只作安全闸；默认近 7 日由页面日期控件组装。
 */
export const WORKBENCH_OPS_MAX_RANGE_DAYS = 31;

export type WorkbenchOpsEncounterScope =
  | typeof WORKBENCH_OPS_SCOPE_INPATIENT
  | typeof WORKBENCH_OPS_SCOPE_OUTPATIENT;

/** 趋势点。 */
export interface WorkbenchOpsTrendPointDto {
  bizDate?: string;
  label?: string;
  value?: number | string;
}

/** 止日收入构成切片。 */
export interface WorkbenchOpsCompositionSliceDto {
  categoryCode?: string;
  categoryName?: string;
  saleAmount?: number | string;
}

/** IF-RPT-WBO-01 请求。 */
export interface LoadWorkbenchOpsOverviewRequest {
  encounterScope: WorkbenchOpsEncounterScope;
  /** 起日 YYYY-MM-DD，前端组装。 */
  dateFrom: string;
  /** 止日 YYYY-MM-DD，前端组装。 */
  dateTo: string;
}

/** IF-RPT-WBO-01 响应。 */
export interface LoadWorkbenchOpsOverviewResponse {
  encounterScope?: string;
  dateFrom?: string;
  dateTo?: string;
  /** 窗止日结算人次。 */
  todayVolume?: number;
  /** 窗止日售价合计（元）。 */
  todayIncome?: number | string;
  volumeTrend?: WorkbenchOpsTrendPointDto[];
  incomeTrend?: WorkbenchOpsTrendPointDto[];
  composition?: WorkbenchOpsCompositionSliceDto[];
}

/**
 * 加载经营概览（止日摘要 + 日窗趋势 + 止日构成）。
 *
 * @param data 就诊范围与前端日窗
 */
export function loadWorkbenchOpsOverviewApi(data: LoadWorkbenchOpsOverviewRequest) {
  return reportPost<LoadWorkbenchOpsOverviewResponse>(
    `${BASE}/loadWorkbenchOpsOverview`,
    data,
  );
}
