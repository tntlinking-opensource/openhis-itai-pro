/**
 * 医技工作量统计 — POST /api/app/medicalTechWorkloadReport/{methodName}
 */
import { reportPost } from '#/constants/report-request-timeout';
import type { PageParams } from '#/types/api-response';
import type { ExcelExportColumnPayload } from '#/utils/export/build-excel-export-columns';

import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

import type {
  EncounterScope,
  NurseConsumableDetailRowDto,
  NurseConsumableItemChipDto,
  NurseConsumableSummaryRowDto,
  NurseExecutionDetailRowDto,
  NurseExecutionSummaryRowDto,
  NurseMainTabCode,
  NurseWorkloadNurseCardDto,
  NurseWorkloadQueryFilter,
  NurseWorkloadStationCardDto,
  OptionDto,
} from './nurse-workload';

import {
  ENCOUNTER_SCOPE_INPATIENT,
  ENCOUNTER_SCOPE_OUTPATIENT,
  NURSE_MAIN_TAB_CONSUMABLE,
  NURSE_MAIN_TAB_EXECUTION,
} from './nurse-workload';

const BASE = '/medicalTechWorkloadReport';

export { ENCOUNTER_SCOPE_INPATIENT, ENCOUNTER_SCOPE_OUTPATIENT };
export type { EncounterScope, OptionDto };

export const MEDICAL_TECH_MAIN_TAB_EXECUTION = NURSE_MAIN_TAB_EXECUTION;
export const MEDICAL_TECH_MAIN_TAB_CONSUMABLE = NURSE_MAIN_TAB_CONSUMABLE;
export type MedicalTechMainTabCode = NurseMainTabCode;

export type LoadMedicalTechWorkloadFormInitRequest = {
  encounterScope?: EncounterScope;
  organizationIds?: string[];
  organizationId?: string;
};

export type LoadMedicalTechWorkloadFormInitResponse = {
  defaultEncounterScope?: EncounterScope;
  defaultDateFrom?: string;
  defaultDateTo?: string;
  encounterScopeOptions?: OptionDto[];
  /** 医技人员下拉（契约同护士 nurseOptions）。 */
  nurseOptions?: OptionDto[];
  organizationOptions?: OptionDto[];
  discountFeatureEnabled?: boolean;
};

export type MedicalTechWorkloadQueryFilter = NurseWorkloadQueryFilter;

export type MedicalTechExecutionSummaryRowDto = NurseExecutionSummaryRowDto;
export type MedicalTechExecutionDetailRowDto = NurseExecutionDetailRowDto;

export interface SummarizeMedicalTechExecutionWorkloadResponse {
  rows?: MedicalTechExecutionSummaryRowDto[];
  totalSaleAmount?: number | string;
  totalDiscountAmount?: number | string;
  totalActualReceivedAmount?: number | string;
  totalPurchaseAmount?: number | string | null;
  totalExecutionCount?: number;
}

export interface PageMedicalTechExecutionWorkloadDetailRequest
  extends MedicalTechWorkloadQueryFilter,
    PageParams {}

export interface PageMedicalTechExecutionWorkloadDetailResponse {
  total?: number;
  pageNo?: number;
  pageSize?: number;
  rows?: MedicalTechExecutionDetailRowDto[];
}

export type MedicalTechConsumableSummaryRowDto = NurseConsumableSummaryRowDto;
export type MedicalTechConsumableDetailRowDto = NurseConsumableDetailRowDto;

export interface SummarizeMedicalTechConsumableWorkloadResponse {
  rows?: MedicalTechConsumableSummaryRowDto[];
  totalSaleAmount?: number | string;
  totalDiscountAmount?: number | string;
  totalActualReceivedAmount?: number | string;
  totalPurchaseAmount?: number | string | null;
  totalQuantity?: number | string;
}

export interface PageMedicalTechConsumableWorkloadDetailRequest
  extends MedicalTechWorkloadQueryFilter,
    PageParams {}

export interface PageMedicalTechConsumableWorkloadDetailResponse {
  total?: number;
  pageNo?: number;
  pageSize?: number;
  rows?: MedicalTechConsumableDetailRowDto[];
}

export interface ExportMedicalTechWorkloadDetailRequest extends MedicalTechWorkloadQueryFilter {
  mainTabCode: MedicalTechMainTabCode;
  exportColumns?: ExcelExportColumnPayload[];
}

export interface ExportMedicalTechWorkloadDetailResponse {
  fileName?: string;
  contentType?: string;
  fileBytes?: string;
  truncated?: boolean;
  exportedRowCount?: number;
  mainTabCode?: MedicalTechMainTabCode;
}

export type MedicalTechConsumableItemChipDto = NurseConsumableItemChipDto;
export type MedicalTechWorkloadStaffCardDto = NurseWorkloadNurseCardDto;
export type MedicalTechWorkloadStationCardDto = NurseWorkloadStationCardDto;

export interface ListMedicalTechWorkloadStaffCardsResponse {
  cards?: MedicalTechWorkloadStaffCardDto[];
  stationCards?: MedicalTechWorkloadStationCardDto[];
  totalExecutionCount?: number;
  totalExecutionSaleAmount?: number | string;
  totalExecutionDiscountAmount?: number | string;
  totalExecutionActualReceivedAmount?: number | string;
  totalConsumableQuantity?: number | string;
  totalConsumableSaleAmount?: number | string;
  totalConsumableDiscountAmount?: number | string;
  totalConsumableActualReceivedAmount?: number | string;
  totalConsumablePurchaseAmount?: number | string | null;
  /** 药品售价合计（已含于总售价，页脚独立块）。 */
  totalMedicationSaleAmount?: number | string;
}

/** 页面初始化：就诊范围、医技科室、人员下拉与默认日期。 */
export async function loadMedicalTechWorkloadFormInitApi(
  body?: LoadMedicalTechWorkloadFormInitRequest,
) {
  return reportPost<LoadMedicalTechWorkloadFormInitResponse>(
    `${BASE}/loadMedicalTechWorkloadFormInit`,
    body ?? {},
  );
}

/** 医技人员卡片墙批量查询（一次扫库按人分桶）。 */
export async function listMedicalTechWorkloadStaffCardsApi(body: MedicalTechWorkloadQueryFilter) {
  return reportPost<ListMedicalTechWorkloadStaffCardsResponse>(
    `${BASE}/listMedicalTechWorkloadStaffCards`,
    body,
  );
}

/** 诊疗执行汇总。 */
export async function summarizeMedicalTechExecutionWorkloadApi(body: MedicalTechWorkloadQueryFilter) {
  return reportPost<SummarizeMedicalTechExecutionWorkloadResponse>(
    `${BASE}/summarizeMedicalTechExecutionWorkload`,
    body,
  );
}

/** 诊疗执行明细分页。 */
export async function pageMedicalTechExecutionWorkloadDetailApi(
  body: PageMedicalTechExecutionWorkloadDetailRequest,
) {
  const res = await reportPost<PageMedicalTechExecutionWorkloadDetailResponse>(
    `${BASE}/pageMedicalTechExecutionWorkloadDetail`,
    body,
  );
  const { content, totalCount } = parsePagedRowsFromApiData<MedicalTechExecutionDetailRowDto>(res);
  return {
    ...res,
    rows: content.length > 0 ? content : (res.rows ?? []),
    total: totalCount || res.total || 0,
  };
}

/** 耗材使用汇总。 */
export async function summarizeMedicalTechConsumableWorkloadApi(body: MedicalTechWorkloadQueryFilter) {
  return reportPost<SummarizeMedicalTechConsumableWorkloadResponse>(
    `${BASE}/summarizeMedicalTechConsumableWorkload`,
    body,
  );
}

/** 耗材使用明细分页。 */
export async function pageMedicalTechConsumableWorkloadDetailApi(
  body: PageMedicalTechConsumableWorkloadDetailRequest,
) {
  const res = await reportPost<PageMedicalTechConsumableWorkloadDetailResponse>(
    `${BASE}/pageMedicalTechConsumableWorkloadDetail`,
    body,
  );
  const { content, totalCount } = parsePagedRowsFromApiData<MedicalTechConsumableDetailRowDto>(res);
  return {
    ...res,
    rows: content.length > 0 ? content : (res.rows ?? []),
    total: totalCount || res.total || 0,
  };
}

/** 导出当前主 Tab 明细 Excel。 */
export async function exportMedicalTechWorkloadDetailApi(body: ExportMedicalTechWorkloadDetailRequest) {
  return reportPost<ExportMedicalTechWorkloadDetailResponse>(
    `${BASE}/exportMedicalTechWorkloadDetail`,
    body,
  );
}