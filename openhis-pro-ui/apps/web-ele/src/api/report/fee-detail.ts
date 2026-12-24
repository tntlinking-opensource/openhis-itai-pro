/**
 * 门诊/住院费用明细报表 — outpatientFeeDetailReport / inpatientFeeDetailReport
 */
import { reportPost } from '#/constants/report-request-timeout';
import type { ApiOptionItem, PageParams } from '#/types/api-response';
import type { ExcelExportColumnPayload } from '#/utils/export/build-excel-export-columns';
import type { BinaryExportResult } from '#/utils/export/download-binary-export';

import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

/** 报表场景：门诊或住院。 */
export type FeeDetailReportScope = 'inpatient' | 'outpatient';

/** 呈现模式：汇总。 */
export const PRESENTATION_MODE_SUMMARY = 'SUMMARY' as const;
/** 呈现模式：明细。 */
export const PRESENTATION_MODE_DETAIL = 'DETAIL' as const;
export type PresentationModeCode =
  | typeof PRESENTATION_MODE_DETAIL
  | typeof PRESENTATION_MODE_SUMMARY;

/** 明细行合并：逐条发生行（须显式传；住院明细默认不用）。 */
export const LINE_MERGE_MODE_LINE = 'LINE' as const;
/** 明细行合并：同就诊块内按产品品规净合计（住院明细默认）。 */
export const LINE_MERGE_MODE_BY_DEFINITION = 'BY_DEFINITION' as const;
export type FeeDetailLineMergeMode =
  | typeof LINE_MERGE_MODE_BY_DEFINITION
  | typeof LINE_MERGE_MODE_LINE;

/** 汇总维：按费用类型（fin_type，默认）。 */
export const SUMMARY_DIMENSION_FIN_TYPE = 'FIN_TYPE' as const;
/** 汇总维：按开立科室。 */
export const SUMMARY_DIMENSION_DEPARTMENT = 'DEPARTMENT' as const;
/** 汇总维：按费用大类。 */
export const SUMMARY_DIMENSION_FEE_CATEGORY = 'FEE_CATEGORY' as const;
/** 汇总维：按品规/项目。 */
export const SUMMARY_DIMENSION_ITEM = 'ITEM' as const;
/** 汇总维：按患者（按就诊分桶；展示患者姓名；挂医保分摊四列）。 */
export const SUMMARY_DIMENSION_PATIENT = 'PATIENT' as const;
export type FeeDetailSummaryDimension =
  | typeof SUMMARY_DIMENSION_DEPARTMENT
  | typeof SUMMARY_DIMENSION_FEE_CATEGORY
  | typeof SUMMARY_DIMENSION_FIN_TYPE
  | typeof SUMMARY_DIMENSION_ITEM
  | typeof SUMMARY_DIMENSION_PATIENT;

/** 住院结算状态：全部（已结+待结并集）。 */
export const SETTLEMENT_STATUS_ALL = 'ALL' as const;
/** 住院结算状态：已结算（空筛/默认）。 */
export const SETTLEMENT_STATUS_SETTLED = 'SETTLED' as const;
/** 住院结算状态：待结算。 */
export const SETTLEMENT_STATUS_PENDING = 'PENDING_SETTLEMENT' as const;

function resolveReportBase(scope: FeeDetailReportScope): string {
  if (scope === 'inpatient') {
    return '/inpatientFeeDetailReport';
  }
  return '/outpatientFeeDetailReport';
}

export interface LoadFeeDetailReportPageInitResponse {
  defaultDateFrom?: string;
  defaultDateTo?: string;
  defaultPageSize?: number;
  defaultActiveTab?: string;
  tradeDirectionOptions?: ApiOptionItem[];
  feeCategoryOptions?: ApiOptionItem[];
  medicationSubCategoryOptions?: ApiOptionItem[];
  activitySubCategoryOptions?: ApiOptionItem[];
  deviceSubCategoryOptions?: ApiOptionItem[];
  /** 开立科室下拉（复用后端 registrationDepartmentOptions 科室主数据）。 */
  registrationDepartmentOptions?: ApiOptionItem[];
  cashierOptions?: ApiOptionItem[];
  feeNatureOptions?: ApiOptionItem[];
  /** 住院：结算状态筛（全部/已结算/待结算）。 */
  settlementStatusOptions?: ApiOptionItem[];
  presentationModeOptions?: ApiOptionItem[];
  /** 汇总维度下拉（仅汇总 Tab）。 */
  summaryDimensionOptions?: ApiOptionItem[];
  /** 是否已配置有效折扣（ACTIVE 配置>0；明细 Tab 展示优惠/实收）。 */
  discountFeatureEnabled?: boolean;
}

export interface FeeDetailReportQueryFilter {
  dateFrom: string;
  dateTo: string;
  /** @deprecated 报表中心改用 requestingOrgIds */
  registrationDepartmentId?: string;
  /** @deprecated 开立科室单选；报表中心改用 requestingOrgIds */
  requestingOrgId?: string;
  /** 开立科室多选（账单 requesting_org_id） */
  requestingOrgIds?: string[];
  feeCategoryCodes?: string[];
  subCategoryCodes?: string[];
  patientKeyword?: string;
  productNameKeyword?: string;
  productCodeKeyword?: string;
  cashierId?: string;
  /** 明细 Tab 生效；汇总强制净视角。 */
  tradeDirection?: string;
  /** 费用性质合同 bus_no；空则不筛选。 */
  feeNatureContractNo?: string;
  /**
   * 住院结算状态筛：ALL / SETTLED / PENDING_SETTLEMENT；空则后端默认 SETTLED。
   * 门诊报表忽略。
   */
  settlementStatus?: string;
  /** 汇总维度；仅汇总 Tab / 汇总导出生效。 */
  summaryDimension?: string;
  /**
   * 明细行合并：LINE / BY_DEFINITION；仅住院明细 Tab / 明细导出。
   * 空默认 BY_DEFINITION（同就诊内同产品品规净合计）；LINE = 逐条展示落库数量。
   */
  lineMergeMode?: FeeDetailLineMergeMode | string;
}

export interface FeeDetailReportSummaryRowDto {
  /** 汇总维度 code。 */
  summaryDimension?: string;
  /** 维度分桶键（PATIENT=encounterId）。 */
  dimensionKey?: string;
  /** 维度展示名（PATIENT=患者姓名）。 */
  dimensionName?: string;
  /** FIN_TYPE 维兼容。 */
  finTypeCode?: string;
  finTypeDisplay?: string;
  /**
   * 数量合计：非科室维=收费行 quantity 带符号代数和；
   * DEPARTMENT=结算人次（仅已结；待结不计；一人归属净售价最大开立科室）。
   */
  quantityTotal?: number | string;
  purchaseUnitPrice?: number | string;
  saleUnitPrice?: number | string;
  purchaseAmountTotal?: number | string;
  saleAmountTotal?: number | string;
  /** PATIENT：该就诊支付头优惠（去重，退费为负）。 */
  discountAmount?: number | string;
  /** PATIENT：售价合计 − 优惠金额。 */
  actualReceivedAmount?: number | string;
  /** PATIENT：就诊编号（门诊号/住院号）。 */
  busNo?: string;
  /** PATIENT：结算日期时间。 */
  settlementTime?: string;
  /** PATIENT：就诊科室。 */
  organizationName?: string;
  /** PATIENT：自费 / 省医保 / 市医保。 */
  insuranceCategoryDisplay?: string;
  /** PATIENT：职工 / 居民；自费可空。 */
  personnelTypeDisplay?: string;
  /** PATIENT：医疗费总额。 */
  medfeeSumamt?: number | string;
  /** PATIENT：基金支付总额（自费为 0）。 */
  fundPaySumamt?: number | string;
  /** PATIENT：个人账户支付（自费为 0）。 */
  acctPay?: number | string;
  /** PATIENT：现金支付。 */
  psnCashPay?: number | string;
}

export interface FeeDetailReportSummaryFooterDto {
  /** 数量合计（科室维=已结结算人次全窗去重，与各科加总一致）。 */
  quantityTotal?: number | string;
  purchaseAmountTotal?: number | string;
  saleAmountTotal?: number | string;
  /** 优惠合计（支付头 cashier_discount_amount 按 payment 去重；不摊到维度行）。 */
  discountAmountTotal?: number | string;
}

export interface SummarizeFeeDetailReportResponse {
  rows?: FeeDetailReportSummaryRowDto[];
  footer?: FeeDetailReportSummaryFooterDto;
}

export interface FeeDetailAmountSummaryDto {
  baseAmountTotal?: number | string;
  discountAmountTotal?: number | string;
  receivableAmountTotal?: number | string;
  discountedAmountTotal?: number | string;
  lineAmountTotal?: number | string;
  purchaseAmountTotal?: number | string;
  saleAmountTotal?: number | string;
  actualReceivedAmountTotal?: number | string;
  insuranceAmountTotal?: number | string;
  selfPayAmountTotal?: number | string;
}

export interface FeeDetailLineDto {
  chargeItemId?: string;
  paymentId?: string;
  feeCategoryCode?: string;
  feeCategoryDisplay?: string;
  subCategoryCode?: string;
  subCategoryDisplay?: string;
  productName?: string;
  productCode?: string;
  specification?: string;
  quantityValue?: number | string;
  quantityUnitDisplay?: string;
  orderingDoctorId?: string;
  orderingDoctorName?: string;
  /** 执行人主键 */
  performerId?: string;
  /** 执行人姓名 */
  performerName?: string;
  cashierId?: string;
  cashierName?: string;
  billDate?: string;
  tradeDirection?: string;
  /** 费用性质合同 bus_no（账单账户）。 */
  feeNatureContractNo?: string;
  /** 费用性质展示（ChargeItem.account_id → 合同名）。 */
  feeNatureDisplay?: string;
  insuranceLevelDisplay?: string;
  baseAmount?: number | string;
  discountAmount?: number | string;
  receivableAmount?: number | string;
  discountedAmount?: number | string;
  purchaseUnitPrice?: number | string;
  purchaseAmount?: number | string;
  saleUnitPrice?: number | string;
  saleAmount?: number | string;
  actualReceivedAmount?: number | string;
  insuranceAmount?: number | string;
  selfPayAmount?: number | string;
  discountRateDisplay?: string;
}

export interface FeeDetailEncounterBlockDto {
  encounterId?: string;
  patientName?: string;
  busNo?: string;
  registrationDepartmentName?: string;
  /** 开立科室名（账单 requesting_org_id） */
  requestingOrgName?: string;
  encounterDate?: string;
  feeNatureContractNo?: string;
  feeNatureDisplay?: string;
  medType?: string;
  medTypeDisplay?: string;
  lines?: FeeDetailLineDto[];
  subtotal?: FeeDetailAmountSummaryDto;
}

export interface PageFeeDetailReportParams extends FeeDetailReportQueryFilter, PageParams {}

export interface PageFeeDetailReportResponse {
  content?: FeeDetailEncounterBlockDto[];
  totalCount?: number;
  pageNo?: number;
  pageSize?: number;
  /** 页脚合计；进价合计可能延后由列角 IF 回填。 */
  summary?: FeeDetailAmountSummaryDto;
  /** 是否已配置有效折扣（与 init 同真源；明细表显隐）。 */
  discountFeatureEnabled?: boolean;
}

/** 明细分页进价列角（异步回填页脚进价合计）。 */
export interface SummarizeFeeDetailPurchaseCornerResponse {
  purchaseAmountTotal?: number | string;
}

export interface ExportFeeDetailReportParams extends FeeDetailReportQueryFilter {
  presentationMode: PresentationModeCode | string;
  /** 当前 Tab 可见列 → 后端 Excel 列裁剪 */
  exportColumns?: ExcelExportColumnPayload[];
}

export type ExportFeeDetailReportResponse = BinaryExportResult & {
  rowCount?: number;
};

/** 页初始化。 */
export async function loadFeeDetailReportPageInitApi(scope: FeeDetailReportScope) {
  const base = resolveReportBase(scope);
  const method =
    scope === 'inpatient'
      ? 'loadInpatientFeeDetailReportPageInit'
      : 'loadOutpatientFeeDetailReportPageInit';
  return reportPost<LoadFeeDetailReportPageInitResponse>(`${base}/${method}`, {});
}

/** 费用类型净汇总。 */
export async function summarizeFeeDetailReportApi(
  scope: FeeDetailReportScope,
  body: FeeDetailReportQueryFilter,
) {
  const base = resolveReportBase(scope);
  const method =
    scope === 'inpatient'
      ? 'summarizeInpatientFeeDetailReport'
      : 'summarizeOutpatientFeeDetailReport';
  return reportPost<SummarizeFeeDetailReportResponse>(`${base}/${method}`, body);
}

/** 就诊块明细分页。 */
export async function pageFeeDetailReportApi(
  scope: FeeDetailReportScope,
  body: PageFeeDetailReportParams,
) {
  const base = resolveReportBase(scope);
  const method =
    scope === 'inpatient' ? 'pageInpatientFeeDetailReport' : 'pageOutpatientFeeDetailReport';
  const res = await reportPost<PageFeeDetailReportResponse>(`${base}/${method}`, body);
  // 统一剥分页包装，避免 totalCount 丢失导致「共 N 条」为 0、翻页控件不可用
  const { content, totalCount, pageNo, pageSize } =
    parsePagedRowsFromApiData<FeeDetailEncounterBlockDto>(res);
  return {
    ...res,
    content,
    totalCount: totalCount || Number(res?.totalCount ?? 0),
    pageNo: pageNo ?? res?.pageNo,
    pageSize: pageSize ?? res?.pageSize,
    summary: res?.summary,
    discountFeatureEnabled: res?.discountFeatureEnabled,
  } satisfies PageFeeDetailReportResponse;
}

/**
 * 明细分页进价列角：与 page 同筛选，异步回填页脚「进价合计」。
 *
 * @param scope 门诊/住院
 * @param body 与明细分页同筛选（分页可省略）
 */
export async function summarizeFeeDetailPurchaseCornerApi(
  scope: FeeDetailReportScope,
  body: FeeDetailReportQueryFilter,
) {
  const base = resolveReportBase(scope);
  const method =
    scope === 'inpatient'
      ? 'summarizeInpatientFeeDetailPurchaseCorner'
      : 'summarizeOutpatientFeeDetailPurchaseCorner';
  return reportPost<SummarizeFeeDetailPurchaseCornerResponse>(`${base}/${method}`, body);
}

/** 按当前 Tab 导出。 */
export async function exportFeeDetailReportApi(
  scope: FeeDetailReportScope,
  body: ExportFeeDetailReportParams,
) {
  const base = resolveReportBase(scope);
  const method =
    scope === 'inpatient' ? 'exportInpatientFeeDetailReport' : 'exportOutpatientFeeDetailReport';
  return reportPost<ExportFeeDetailReportResponse>(`${base}/${method}`, body);
}
