/**
 * 皮试记录报表 — AS-RPT-017 IF-RPT-STR-01～03
 * POST /api/app/skinTestRecordReport/{methodName}
 */
import { reportPost } from '#/constants/report-request-timeout';
import type { ApiOptionItem, PageParams } from '#/types/api-response';
import type { ExcelExportColumnPayload } from '#/utils/export/build-excel-export-columns';
import type { BinaryExportResult } from '#/utils/export/download-binary-export';

const BASE = '/skinTestRecordReport';

/** 就诊范围：全部。 */
export const ENCOUNTER_SCOPE_ALL = 'ALL' as const;
/** 就诊范围：门诊。 */
export const ENCOUNTER_SCOPE_AMB = 'AMB' as const;
/** 就诊范围：住院。 */
export const ENCOUNTER_SCOPE_IMP = 'IMP' as const;

/** 临床结果筛：全部。 */
export const CLINICAL_STATUS_ALL = 'ALL' as const;

/** IF-RPT-STR-01 页初始化 */
export interface LoadSkinTestRecordReportPageInitResponse {
  defaultDateFrom?: string;
  defaultDateTo?: string;
  defaultPageSize?: number;
  defaultEncounterScope?: string;
  defaultClinicalStatusCode?: string;
  encounterScopeOptions?: ApiOptionItem[];
  clinicalStatusOptions?: ApiOptionItem[];
}

/** 筛选条件 */
export interface SkinTestRecordReportQueryFilter {
  dateFrom: string;
  dateTo: string;
  encounterScope: string;
  clinicalStatusCode?: string;
  patientKeyword?: string;
}

/** 明细行 */
export interface SkinTestRecordReportRowDto {
  allergyRecordId?: string;
  encounterId?: string;
  patientId?: string;
  encounterClassText?: string;
  organizationName?: string;
  encounterBusNo?: string;
  patientName?: string;
  genderText?: string;
  ageText?: string;
  bedDisplay?: string;
  feeNatureDisplay?: string;
  inpatientDays?: number | null;
  admissionOrVisitStartTime?: string;
  diagnosisText?: string;
  medicationName?: string;
  openDoctorName?: string;
  executedStatusText?: string;
  lotNumber?: string;
  clinicalStatusText?: string;
  practitionerName?: string;
  checkPractitionerName?: string;
  recordedDate?: string;
  lastReactionOccurrence?: string;
  description?: string;
}

export interface PageSkinTestRecordReportRequest
  extends SkinTestRecordReportQueryFilter,
    PageParams {}

export interface PageSkinTestRecordReportResponse {
  content?: SkinTestRecordReportRowDto[];
  totalCount?: number;
  pageNo?: number;
  pageSize?: number;
}

export interface ExportSkinTestRecordReportRequest extends SkinTestRecordReportQueryFilter {
  exportColumns?: ExcelExportColumnPayload[];
}

export type ExportSkinTestRecordReportResponse = BinaryExportResult;

/** IF-RPT-STR-01：页初始化 */
export async function loadSkinTestRecordReportPageInitApi() {
  return reportPost<LoadSkinTestRecordReportPageInitResponse>(
    `${BASE}/loadSkinTestRecordReportPageInit`,
    {},
  );
}

/** IF-RPT-STR-02：分页查询 */
export async function pageSkinTestRecordReportApi(body: PageSkinTestRecordReportRequest) {
  return reportPost<PageSkinTestRecordReportResponse>(
    `${BASE}/pageSkinTestRecordReport`,
    body,
  );
}

/** IF-RPT-STR-03：导出 Excel */
export async function exportSkinTestRecordReportApi(body: ExportSkinTestRecordReportRequest) {
  return reportPost<ExportSkinTestRecordReportResponse>(
    `${BASE}/exportSkinTestRecordReport`,
    body,
  );
}
