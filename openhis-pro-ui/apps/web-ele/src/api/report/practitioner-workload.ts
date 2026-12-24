/**
 * 科室/医生工作量统计 — POST /api/app/practitionerWorkload/{methodName}
 */
import { reportPost } from '#/constants/report-request-timeout';
import type { PageParams } from '#/types/api-response';
import type { ExcelExportColumnPayload } from '#/utils/export/build-excel-export-columns';

import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

const BASE = '/practitionerWorkload';

export const ENCOUNTER_SCOPE_OUTPATIENT = 'OUTPATIENT' as const;
export const ENCOUNTER_SCOPE_INPATIENT = 'INPATIENT' as const;
export type EncounterScope = typeof ENCOUNTER_SCOPE_INPATIENT | typeof ENCOUNTER_SCOPE_OUTPATIENT;

export const WORKLOAD_TAB_SUMMARY = 'SUMMARY' as const;
export const WORKLOAD_TAB_DETAIL = 'DETAIL' as const;

export interface OptionDto {
  value?: string;
  label?: string;
}

export interface LoadPractitionerWorkloadPageInitRequest {
  encounterScope?: EncounterScope;
  /** 多选开立科室（有值时级联医生下拉）。 */
  organizationIds?: string[];
  /** 遗留单科室；与 organizationIds 单元素兼容。 */
  organizationId?: string;
  requestingOrgIds?: string[];
  requestingOrgId?: string;
}

export interface LoadPractitionerWorkloadPageInitResponse {
  encounterScopeOptions?: OptionDto[];
  defaultEncounterScope?: EncounterScope;
  organizationOptions?: OptionDto[];
  practitionerOptions?: OptionDto[];
  defaultDateFrom?: string;
  defaultDateTo?: string;
  defaultActiveTab?: string;
  /** 是否已配置有效折扣内容。 */
  discountFeatureEnabled?: boolean;
}

export interface PractitionerWorkloadQueryFilter {
  encounterScope: EncounterScope;
  dateFrom: string;
  dateTo: string;
  /** 开立科室多选（ChargeItem.requesting_org_id）。 */
  requestingOrgIds?: string[];
  organizationIds?: string[];
  /** 开立科室（ChargeItem.requesting_org_id）；仅单选时兼容提交。 */
  requestingOrgId?: string;
  /** 遗留字段；与 requestingOrgId 同值提交。 */
  organizationId?: string;
  practitionerId?: string;
}

export interface PractitionerWorkloadFinTypeRowDto {
  finTypeCode?: string;
  finTypeDisplay?: string;
  saleAmount?: number | string;
  discountAmount?: number | string;
  actualReceivedAmount?: number | string;
  purchaseAmount?: number | string;
}

export interface PractitionerWorkloadRegistrationRowDto {
  serviceTypeId?: string;
  serviceTypeName?: string;
  netChargeCount?: number;
}

export interface PractitionerWorkloadSummaryTotalsDto {
  saleAmountTotal?: number | string;
  /** 药品售价合计（仅药品类目）。 */
  medicationSaleTotal?: number | string;
  discountAmountTotal?: number | string;
  actualReceivedAmountTotal?: number | string;
  purchaseAmountTotal?: number | string;
  registrationNetCountTotal?: number;
  /** 接诊人数（distinct encounter）。 */
  encounterCountTotal?: number;
  /** 处方数量（仅药品；按药品请求 prescription_no 去重，同方多味计 1）。 */
  prescriptionCountTotal?: number;
  /** 诊疗项目总数量（distinct 诊疗 + 耗材医嘱）。 */
  activityItemCountTotal?: number;
  /** 结算人次合计（已结患者去重；与各科室行加总一致）。 */
  settlementPersonTimesTotal?: number;
}

/**
 * 各开立科室汇总行（对齐费用明细按科室：结算人次 + 售价/优惠/实收/进价）。
 */
export interface PractitionerWorkloadDepartmentSettlementRowDto {
  organizationId?: string;
  organizationName?: string;
  /** 结算人次（一人一科；对齐费用明细科室维数量列）。 */
  settlementPersonTimes?: number;
  /** 售价合计（收入；对齐费用明细科室维售价合计）。 */
  saleAmount?: number | string;
  /** 优惠合计（行级折让；与页脚同口径；已配置有效折扣时展示）。 */
  discountAmount?: number | string;
  /** 实收合计（折后应收；与页脚同口径；已配置有效折扣时展示）。 */
  actualReceivedAmount?: number | string;
  /** 进价合计（成本；对齐费用明细科室维进价合计）。 */
  purchaseAmount?: number | string;
}

export interface QueryPractitionerWorkloadSummaryResponse {
  encounterScope?: EncounterScope;
  organizationId?: string;
  organizationName?: string;
  finTypeRows?: PractitionerWorkloadFinTypeRowDto[];
  registrationRows?: PractitionerWorkloadRegistrationRowDto[];
  /** 各科室结算人次（一人一科归属）。 */
  departmentSettlementRows?: PractitionerWorkloadDepartmentSettlementRowDto[];
  summaryTotals?: PractitionerWorkloadSummaryTotalsDto;
}

export interface PractitionerWorkloadDetailLineDto {
  chargeItemId?: string;
  requestingOrgId?: string;
  requestingOrgName?: string;
  catalogTypeDisplay?: string;
  productName?: string;
  productCode?: string;
  specification?: string;
  practitionerId?: string;
  practitionerName?: string;
  enteredDate?: string;
  saleAmount?: number | string;
  discountAmount?: number | string;
  actualReceivedAmount?: number | string;
  purchaseAmount?: number | string;
}

export interface PagePractitionerWorkloadDetailRequest
  extends PageParams,
    PractitionerWorkloadQueryFilter {}

export interface PagePractitionerWorkloadDetailResponse {
  content?: PractitionerWorkloadDetailLineDto[];
  totalCount?: number;
  pageNo?: number;
  pageSize?: number;
  summaryTotals?: PractitionerWorkloadSummaryTotalsDto;
}

export interface ExportPractitionerWorkloadDetailRequest extends PractitionerWorkloadQueryFilter {
  /** 明细表可见列 → 后端 Excel 列裁剪 */
  exportColumns?: ExcelExportColumnPayload[];
}

export interface ExportPractitionerWorkloadDetailResponse {
  fileName?: string;
  contentType?: string;
  body?: string;
  rowCount?: number;
  truncated?: boolean;
}

/** 页面初始化：就诊范围、科室/医生下拉与默认日期。 */
export async function loadPractitionerWorkloadPageInitApi(
  body?: LoadPractitionerWorkloadPageInitRequest,
) {
  return reportPost<LoadPractitionerWorkloadPageInitResponse>(
    `${BASE}/loadPractitionerWorkloadPageInit`,
    body ?? {},
  );
}

/** 工作量汇总查询。 */
export async function queryPractitionerWorkloadSummaryApi(body: PractitionerWorkloadQueryFilter) {
  return reportPost<QueryPractitionerWorkloadSummaryResponse>(
    `${BASE}/queryPractitionerWorkloadSummary`,
    body,
  );
}

export interface ListPractitionerWorkloadDoctorCardsRequest
  extends PractitionerWorkloadQueryFilter {
  /** 医生主键列表（须原样 string，禁止 Number）。 */
  practitionerIds: string[];
}

export interface PractitionerWorkloadDoctorCardDto {
  practitionerId?: string;
  /** 医生姓名（后端补齐；可含科室下拉外的开单/接诊医生）。 */
  practitionerName?: string;
  summaryTotals?: PractitionerWorkloadSummaryTotalsDto;
}

export interface ListPractitionerWorkloadDoctorCardsResponse {
  cards?: PractitionerWorkloadDoctorCardDto[];
}

/** 医生卡片墙批量查询（一次扫库按人分桶；卡片仅 summaryTotals）。 */
export async function listPractitionerWorkloadDoctorCardsApi(
  body: ListPractitionerWorkloadDoctorCardsRequest,
) {
  return reportPost<ListPractitionerWorkloadDoctorCardsResponse>(
    `${BASE}/listPractitionerWorkloadDoctorCards`,
    body,
  );
}

/** 工作量明细分页。 */
export async function pagePractitionerWorkloadDetailApi(
  body: PagePractitionerWorkloadDetailRequest,
) {
  const res = await reportPost<PagePractitionerWorkloadDetailResponse>(
    `${BASE}/pagePractitionerWorkloadDetail`,
    body,
  );
  const { content, totalCount } = parsePagedRowsFromApiData<PractitionerWorkloadDetailLineDto>(res);
  return {
    ...res,
    content,
    totalCount,
  };
}

/** 导出工作量明细 Excel。 */
export async function exportPractitionerWorkloadDetailApi(
  body: ExportPractitionerWorkloadDetailRequest,
) {
  return reportPost<ExportPractitionerWorkloadDetailResponse>(
    `${BASE}/exportPractitionerWorkloadDetail`,
    body,
  );
}
