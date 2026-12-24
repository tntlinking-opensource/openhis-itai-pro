/**
 * 门诊日志报表 — AS-RPT-016 IF-RPT-OPL-01～03
 * POST /api/app/outpatientLogReport/{methodName}
 */
import { reportPost } from '#/constants/report-request-timeout';
import type { ApiOptionItem, PageParams } from '#/types/api-response';
import type { ExcelExportColumnPayload } from '#/utils/export/build-excel-export-columns';
import type { BinaryExportResult } from '#/utils/export/download-binary-export';

import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

const BASE = '/outpatientLogReport';

/** IF-01 页初始化 */
export interface LoadOutpatientLogReportPageInitResponse {
  defaultDateFrom?: string;
  defaultDateTo?: string;
  defaultPageSize?: number;
  organizationOptions?: ApiOptionItem[];
  practitionerOptions?: ApiOptionItem[];
}

/** 筛选条件 */
export interface OutpatientLogReportQueryFilter {
  dateFrom: string;
  dateTo: string;
  organizationId?: string;
  practitionerId?: string;
  /** 患者姓名（支持拼音/五笔） */
  patientNameKeyword?: string;
  /** 身份证号模糊 */
  idCardLike?: string;
  /** 初复诊：1=初诊 / 0=复诊 */
  firstEnum?: string;
}

/** 明细行（产品全集；前端按院点裁列） */
export interface OutpatientLogReportRowDto {
  encounterId?: string;
  visitDate?: string;
  patientName?: string;
  genderEnumText?: string;
  ageText?: string;
  idCard?: string;
  prfsEnumText?: string;
  populationCategoryText?: string;
  address?: string;
  phone?: string;
  onsetText?: string;
  firstEnumText?: string;
  preliminaryDiagnosis?: string;
  treatmentMethod?: string;
  healthGuidance?: string;
  doctorName?: string;
  organizationName?: string;
}

export interface PageOutpatientLogReportRequest
  extends OutpatientLogReportQueryFilter,
    PageParams {}

export interface PageOutpatientLogReportResponse {
  content?: OutpatientLogReportRowDto[];
  /** SDD 亦可能回 `rows`/`total`；解析层已兼容 */
  rows?: OutpatientLogReportRowDto[];
  totalCount?: number;
  total?: number;
  pageNo?: number;
  pageSize?: number;
}

export interface ExportOutpatientLogReportRequest extends OutpatientLogReportQueryFilter {
  /** 院点可见列 → 后端 Excel 裁剪（与其它报表一致） */
  exportColumns?: ExcelExportColumnPayload[];
}

export type ExportOutpatientLogReportResponse = BinaryExportResult;

/** IF-RPT-OPL-01：页初始化 */
export async function loadOutpatientLogReportPageInitApi() {
  return reportPost<LoadOutpatientLogReportPageInitResponse>(
    `${BASE}/loadOutpatientLogReportPageInit`,
    {},
  );
}

/** IF-RPT-OPL-02：明细分页 */
export async function pageOutpatientLogReportApi(body: PageOutpatientLogReportRequest) {
  const res = await reportPost<PageOutpatientLogReportResponse>(
    `${BASE}/pageOutpatientLogReport`,
    body,
  );
  const { content, totalCount } = parsePagedRowsFromApiData<OutpatientLogReportRowDto>(res);
  return {
    ...res,
    content: content.length > 0 ? content : (res.content ?? res.rows ?? []),
    totalCount: totalCount || Number(res.totalCount ?? res.total ?? 0) || 0,
  };
}

/** IF-RPT-OPL-03：导出 */
export async function exportOutpatientLogReportApi(body: ExportOutpatientLogReportRequest) {
  return reportPost<ExportOutpatientLogReportResponse>(
    `${BASE}/exportOutpatientLogReport`,
    body,
    { responseType: 'json' },
  );
}
