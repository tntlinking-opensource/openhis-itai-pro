/**
 * 住院药房日结 — POST /api/app/inpatientPharmacyDailySettlement/<method>
 */
import type { ApiOptionItem } from '#/types/api-response';

import { publicRequestClient } from '#/api/request';
import { dailySettlementLongRequestConfig } from '#/constants/daily-settlement-request-timeout';

import type {
  PharmacyDailySettlementCategoryRowDto,
  PharmacyDailySettlementDispenseItemDto,
  PharmacyDailySettlementHistoryItemDto,
  PharmacyDailySettlementProductRowDto,
} from '#/api/outpatient/pharmacy-daily-settlement';

export type {
  PharmacyDailySettlementCategoryRowDto,
  PharmacyDailySettlementDispenseItemDto,
  PharmacyDailySettlementHistoryItemDto,
  PharmacyDailySettlementProductRowDto,
} from '#/api/outpatient/pharmacy-daily-settlement';

const BASE = '/inpatientPharmacyDailySettlement';

export interface LoadInpatientPharmacyDailySettlementPageInitResponse {
  defaultDateFrom?: string;
  defaultDateTo?: string;
  pharmacyOptions?: ApiOptionItem[];
  /** 药师岗发药人下拉 */
  practitionerOptions?: ApiOptionItem[];
  /** 重点药类型下拉（基药/监控/集采/抗生素）；品规销售排名筛选 */
  keyDrugTypeOptions?: ApiOptionItem[];
  /** 药品性质下拉（麻醉/精一/精二）；品规销售排名筛选 */
  medicinePropertyOptions?: ApiOptionItem[];
  /** 药品类型下拉（西药/中成药等）；品规销售排名筛选 */
  categoryOptions?: ApiOptionItem[];
}

export interface PreviewInpatientPharmacyDailySettlementRequest {
  dateFrom: string;
  dateTo: string;
  locationId: string;
  /** 发药人软筛；空或不传表示不按人过滤 */
  practitionerIds?: string[];
}

export interface PreviewInpatientPharmacyDailySettlementResponse {
  pendingCount?: number;
  categoryRows?: PharmacyDailySettlementCategoryRowDto[];
  productRows?: PharmacyDailySettlementProductRowDto[];
  items?: PharmacyDailySettlementDispenseItemDto[];
  /** 售价合计：各大类售价总额之和（与头表 total_income / 交账审批金额同口径） */
  totalIncome?: string | number;
  gapHardBlockEarliestAt?: string;
  gapHardBlockMessage?: string;
  gapSoftWarnCount?: number;
  practitionerOptions?: ApiOptionItem[];
}

/** 归一化住院药房预览：待交笔数优先 pendingCount，缺省回落 items.length。 */
export function normalizePreviewInpatientPharmacyDailySettlementResponse(
  raw: PreviewInpatientPharmacyDailySettlementResponse,
): PreviewInpatientPharmacyDailySettlementResponse {
  const pendingFromField = raw.pendingCount;
  const pendingFromItems = raw.items?.length;
  let pendingCount = pendingFromField;
  if (pendingCount == null && pendingFromItems != null) {
    pendingCount = pendingFromItems;
  }
  return {
    ...raw,
    pendingCount: pendingCount ?? 0,
  };
}

export interface SubmitInpatientPharmacyDailySettlementRequest {
  dateFrom: string;
  dateTo: string;
  locationId: string;
  /** 勾选发药行主键（与后端 selectedDispenseIds 对齐） */
  selectedDispenseIds: string[];
}

export interface SubmitInpatientPharmacyDailySettlementResponse {
  settlementId?: string;
  busNo?: string;
  paymentCount?: number;
  statusEnum?: string;
}

export interface WithdrawInpatientPharmacyDailySettlementRequest {
  settlementId: string;
}

export interface PageInpatientPharmacyDailySettlementHistoryRequest {
  submittedFrom: string;
  submittedTo: string;
  pageIndex?: number;
  pageSize?: number;
}

export interface PageInpatientPharmacyDailySettlementHistoryResponse {
  items?: PharmacyDailySettlementHistoryItemDto[];
  total?: number;
  pageIndex?: number;
  pageSize?: number;
}

/** 加载住院药房日结页初始化数据。 */
export async function loadInpatientPharmacyDailySettlementPageInitApi() {
  return publicRequestClient.post<LoadInpatientPharmacyDailySettlementPageInitResponse>(
    `${BASE}/loadInpatientPharmacyDailySettlementPageInit`,
    {},
  );
}

/** 预览住院药房日结汇总与待交明细。 */
export async function previewInpatientPharmacyDailySettlementApi(
  body: PreviewInpatientPharmacyDailySettlementRequest,
) {
  return publicRequestClient.post<PreviewInpatientPharmacyDailySettlementResponse>(
    `${BASE}/previewInpatientPharmacyDailySettlement`,
    body,
    dailySettlementLongRequestConfig(),
  );
}

/** 提交住院药房日结。 */
export async function submitInpatientPharmacyDailySettlementApi(
  body: SubmitInpatientPharmacyDailySettlementRequest,
) {
  return publicRequestClient.post<SubmitInpatientPharmacyDailySettlementResponse>(
    `${BASE}/submitInpatientPharmacyDailySettlement`,
    body,
    dailySettlementLongRequestConfig(),
  );
}

/** 撤回待审住院药房日结。 */
export async function withdrawInpatientPharmacyDailySettlementApi(
  body: WithdrawInpatientPharmacyDailySettlementRequest,
) {
  return publicRequestClient.post<{ settlementId?: string; statusEnum?: string }>(
    `${BASE}/withdrawInpatientPharmacyDailySettlement`,
    body,
  );
}

/** 住院药房交账历史分页。 */
export async function pageInpatientPharmacyDailySettlementHistoryApi(
  body: PageInpatientPharmacyDailySettlementHistoryRequest,
) {
  return publicRequestClient.post<PageInpatientPharmacyDailySettlementHistoryResponse>(
    `${BASE}/pageInpatientPharmacyDailySettlementHistory`,
    body,
  );
}
