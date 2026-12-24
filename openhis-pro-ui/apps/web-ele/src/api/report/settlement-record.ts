/**
 * 门住结算记录统计 — AS-RPT-018 IF-RPT-SSL-01～03
 * POST /api/app/settlementRecordReport/{methodName}
 */
import { reportPost } from '#/constants/report-request-timeout';
import type { ApiOptionItem, PageParams } from '#/types/api-response';
import type { ExcelExportColumnPayload } from '#/utils/export/build-excel-export-columns';
import type { BinaryExportResult } from '#/utils/export/download-binary-export';

const BASE = '/settlementRecordReport';

/** 报表范围：门诊。 */
export const REPORT_SCOPE_AMB = 'AMB' as const;
/** 报表范围：住院。 */
export const REPORT_SCOPE_IMP = 'IMP' as const;

export type SettlementReportScope = typeof REPORT_SCOPE_AMB | typeof REPORT_SCOPE_IMP;

/** 行类型：结算行。 */
export const ROW_KIND_SETTLEMENT = 'SETTLEMENT' as const;
/** 行类型：就诊小计。 */
export const ROW_KIND_SUBTOTAL = 'SUBTOTAL' as const;

/** 费用分项块 */
export interface SettlementRecordReportAmountBlockDto {
  westernMedicineAmount?: string;
  chinesePatentMedicineAmount?: string;
  chineseHerbalMedicineAmount?: string;
  examinationAmount?: string;
  laboratoryAmount?: string;
  treatmentAmount?: string;
  diagnosisFeeAmount?: string;
  nursingAmount?: string;
  bedAmount?: string;
  materialAmount?: string;
  oxygenAmount?: string;
  procedureAmount?: string;
  anesthesiaAmount?: string;
  surgeryAmount?: string;
  bloodTransfusionAmount?: string;
  totalCostAmount?: string;
  insuranceFundAmount?: string;
  insuranceAccountAmount?: string;
  cashPayAmount?: string;
  criticalIllnessAmount?: string;
  depositAmount?: string;
  discountAmount?: string;
}

/** IF-RPT-SSL-01 页初始化请求 */
export interface LoadSettlementRecordReportPageInitRequest {
  reportScope: SettlementReportScope;
}

/** IF-RPT-SSL-01 页初始化响应 */
export interface LoadSettlementRecordReportPageInitResponse {
  reportScope?: string;
  defaultDateFrom?: string;
  defaultDateTo?: string;
  defaultPageSize?: number;
  organizationOptions?: ApiOptionItem[];
  practitionerOptions?: ApiOptionItem[];
  contractCategoryOptions?: ApiOptionItem[];
  insutypeGroupOptions?: ApiOptionItem[];
}

/** 台账行 */
export interface SettlementRecordReportRowDto {
  rowKind?: string;
  paymentId?: string;
  encounterId?: string;
  patientId?: string;
  seqNo?: number;
  encounterBusNo?: string;
  patientName?: string;
  genderText?: string;
  ageText?: string;
  idCardNo?: string;
  phone?: string;
  organizationId?: string;
  organizationName?: string;
  doctorId?: string;
  doctorName?: string;
  feeNatureDisplay?: string;
  personnelTypeDisplay?: string;
  diagnosisText?: string;
  visitStartTime?: string;
  admissionTime?: string;
  dischargeTime?: string;
  settlementTime?: string;
  paymentBusNo?: string;
  paymentStatusCode?: string;
  amounts?: SettlementRecordReportAmountBlockDto;
  westernMedicineAmount?: string;
  chinesePatentMedicineAmount?: string;
  chineseHerbalMedicineAmount?: string;
  examinationAmount?: string;
  laboratoryAmount?: string;
  treatmentAmount?: string;
  diagnosisFeeAmount?: string;
  nursingAmount?: string;
  bedAmount?: string;
  materialAmount?: string;
  oxygenAmount?: string;
  procedureAmount?: string;
  anesthesiaAmount?: string;
  surgeryAmount?: string;
  bloodTransfusionAmount?: string;
  totalCostAmount?: string;
  insuranceFundAmount?: string;
  insuranceAccountAmount?: string;
  cashPayAmount?: string;
  criticalIllnessAmount?: string;
  depositAmount?: string;
  discountAmount?: string;
}

/** 筛选条件 */
export interface SettlementRecordReportQueryFilter {
  reportScope: SettlementReportScope;
  dateFrom: string;
  dateTo: string;
  /** 科室多选 */
  organizationIds?: string[];
  practitionerId?: string;
  patientKeyword?: string;
  /** 费用性质多选：自费/省医保/市医保 */
  contractCategories?: string[];
  /** 人员类别多选：职工/居民 */
  insutypeGroups?: string[];
}

export interface PageSettlementRecordReportRequest
  extends SettlementRecordReportQueryFilter,
    PageParams {}

export interface PageSettlementRecordReportResponse {
  content?: SettlementRecordReportRowDto[];
  totalCount?: number;
  pageNo?: number;
  pageSize?: number;
  footer?: SettlementRecordReportAmountBlockDto;
}

export interface ExportSettlementRecordReportRequest extends SettlementRecordReportQueryFilter {
  exportColumns?: ExcelExportColumnPayload[];
}

export type ExportSettlementRecordReportResponse = BinaryExportResult;

/** IF-RPT-SSL-01：页初始化 */
export async function loadSettlementRecordReportPageInitApi(
  body: LoadSettlementRecordReportPageInitRequest,
) {
  return reportPost<LoadSettlementRecordReportPageInitResponse>(
    `${BASE}/loadSettlementRecordReportPageInit`,
    body,
  );
}

/** IF-RPT-SSL-02：分页查询 */
export async function pageSettlementRecordReportApi(body: PageSettlementRecordReportRequest) {
  return reportPost<PageSettlementRecordReportResponse>(
    `${BASE}/pageSettlementRecordReport`,
    body,
  );
}

/** IF-RPT-SSL-03：导出 */
export async function exportSettlementRecordReportApi(body: ExportSettlementRecordReportRequest) {
  return reportPost<ExportSettlementRecordReportResponse>(
    `${BASE}/exportSettlementRecordReport`,
    body,
  );
}
