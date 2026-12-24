/**
 * 住院患者入出明细报表 — inpatientInOutDetailReport
 */
import { reportPost } from '#/constants/report-request-timeout';
import type { ApiOptionItem, PageParams } from '#/types/api-response';
import type { ExcelExportColumnPayload } from '#/utils/export/build-excel-export-columns';
import type { BinaryExportResult } from '#/utils/export/download-binary-export';

const BASE = '/inpatientInOutDetailReport';

/** 入出状态：全部。 */
export const MOVEMENT_STATUS_ALL = 'ALL' as const;
/** 入出状态：入院。 */
export const MOVEMENT_STATUS_ADMISSION = 'ADMISSION' as const;
/** 入出状态：出院。 */
export const MOVEMENT_STATUS_DISCHARGE = 'DISCHARGE' as const;

export type MovementStatusCode =
  | typeof MOVEMENT_STATUS_ADMISSION
  | typeof MOVEMENT_STATUS_ALL
  | typeof MOVEMENT_STATUS_DISCHARGE;

export interface LoadInpatientInOutDetailReportPageInitResponse {
  defaultDateFrom?: string;
  defaultDateTo?: string;
  defaultPageSize?: number;
  defaultMovementStatus?: MovementStatusCode | string;
  movementStatusOptions?: ApiOptionItem[];
  organizationOptions?: ApiOptionItem[];
  wardOptions?: ApiOptionItem[];
}

export interface ListInpatientInOutDetailWardOptionsRequest {
  organizationId?: string;
}

export interface ListInpatientInOutDetailWardOptionsResponse {
  wardOptions?: ApiOptionItem[];
}

export interface InpatientInOutDetailQueryFilter {
  dateFrom: string;
  dateTo: string;
  movementStatus: MovementStatusCode | string;
  /** true=是；false=否；缺省不传=全部（主档 deceased_date）。 */
  deceasedOnly?: boolean;
  organizationId?: string;
  wardLocationId?: string;
}

export interface InpatientInOutDetailRowDto {
  encounterId?: string;
  busNo?: string;
  patientId?: string;
  patientName?: string;
  genderText?: string;
  ageText?: string;
  /** 身份证号（主档 id_card）。 */
  idCard?: string;
  /** 手机号（主档 phone）。 */
  phone?: string;
  /** 住址（主档地址全文）。 */
  address?: string;
  admissionOrganizationName?: string;
  admissionWardName?: string;
  /** 病区展示（当前/末次，空则入院病区）。 */
  wardName?: string;
  houseName?: string;
  bedName?: string;
  /** 病房床位合并展示（如 518-60）。 */
  houseBedText?: string;
  /** 入院诊断展示。 */
  admissionDiagnosisText?: string;
  /** 出院诊断展示。 */
  dischargeDiagnosisText?: string;
  /** 是否死亡（主档 deceased_date 非空）。 */
  deceased?: boolean;
  /** 是否死亡展示（是/否）。 */
  deceasedText?: string;
  startTime?: string;
  endTime?: string;
  /** 住院天数（即进不计出；在院亦不计当日）。 */
  inpatientDays?: number | null;
  transferTargetText?: string;
  /** 费用性质合同业务号（入院身份）。 */
  feeNatureContractNo?: string;
  /** 费用性质展示（入院身份：用什么入院就是什么）。 */
  feeNatureDisplay?: string;
  /** 住院费用占用合计；空表示无费用占用。 */
  inpatientFeeAmount?: number | string | null;
  transferred?: boolean;
}

export interface InpatientInOutDetailFooterDto {
  admissionPersonTimes?: number;
  dischargePersonTimes?: number;
  /** 当前筛选下全部明细行住院天数合计（忽略分页）。 */
  totalInpatientDays?: number;
}

export interface PageInpatientInOutDetailReportRequest
  extends InpatientInOutDetailQueryFilter,
    PageParams {}

export interface PageInpatientInOutDetailReportResponse {
  content?: InpatientInOutDetailRowDto[];
  totalCount?: number;
  pageNo?: number;
  pageSize?: number;
  showTransferColumn?: boolean;
  footer?: InpatientInOutDetailFooterDto;
}

export interface ExportInpatientInOutDetailReportRequest extends InpatientInOutDetailQueryFilter {
  /** 页面可见列 → 后端 Excel 列裁剪 */
  exportColumns?: ExcelExportColumnPayload[];
}

export type ExportInpatientInOutDetailReportResponse = BinaryExportResult & {
  showTransferColumn?: boolean;
};

/** 加载页初始化（默认日期窗、状态下拉、入院科室）。 */
export async function loadInpatientInOutDetailReportPageInitApi() {
  return reportPost<LoadInpatientInOutDetailReportPageInitResponse>(
    `${BASE}/loadInpatientInOutDetailReportPageInit`,
    {},
  );
}

/** 按入院科室加载病区选项。 */
export async function listInpatientInOutDetailWardOptionsApi(
  body: ListInpatientInOutDetailWardOptionsRequest,
) {
  return reportPost<ListInpatientInOutDetailWardOptionsResponse>(
    `${BASE}/listInpatientInOutDetailWardOptions`,
    body,
  );
}

/** 分页查询入出明细。 */
export async function pageInpatientInOutDetailReportApi(
  body: PageInpatientInOutDetailReportRequest,
) {
  return reportPost<PageInpatientInOutDetailReportResponse>(
    `${BASE}/pageInpatientInOutDetailReport`,
    body,
  );
}

/** 导出入出明细 Excel。 */
export async function exportInpatientInOutDetailReportApi(
  body: ExportInpatientInOutDetailReportRequest,
) {
  return reportPost<ExportInpatientInOutDetailReportResponse>(
    `${BASE}/exportInpatientInOutDetailReport`,
    body,
  );
}
