/**
 * 住院日结交账 — POST /api/app/inpatientDailySettlement/<method>
 */
import type {
  DailySettlementHandoverChannelRowDto,
  DailySettlementHandoverPaymentItemDto,
  DailySettlementHandoverSummaryDto,
} from '#/api/charge/daily-settlement-handover';
import type {
  DailySettlementExpenseNatureSummaryDto,
  DailySettlementSummaryRowDto,
} from '#/api/outpatient/daily-settlement';
import type { ApiOptionItem } from '#/types/api-response';

import { publicRequestClient } from '#/api/request';
import { dailySettlementLongRequestConfig } from '#/constants/daily-settlement-request-timeout';

export type {
  DailySettlementHandoverChannelRowDto,
  DailySettlementHandoverPaymentItemDto,
  DailySettlementHandoverSummaryDto,
} from '#/api/charge/daily-settlement-handover';

const BASE = '/inpatientDailySettlement';

export interface LoadInpatientDailySettlementPageInitResponse {
  defaultDateFrom?: string;
  defaultDateTo?: string;
  expensePropertyOptions?: ApiOptionItem[];
  cashierOptions?: ApiOptionItem[];
  currentCashierId?: string;
  /** 是否已配置有效折扣（ACTIVE 配置>0；下半区展示折扣合计）。 */
  discountFeatureEnabled?: boolean;
}

export interface PreviewInpatientDailySettlementRequest {
  dateFrom: string;
  dateTo: string;
  /** 交账科室（收款日结范围键） */
  orgId: string;
  /** 多选收款人（展示软筛；空表示不按人过滤） */
  cashierIds?: string[];
  expenseProperty?: string;
  /**
   * 是否装配患者分项；默认 false（月窗只出日结合计）。
   * 切「患者分项」Tab / 打印患者分项时传 true。
   */
  includePatientSummaries?: boolean;
}

/** 上半区：fin_type_code 字典驱动的财务类别行。 */
export interface InpatientDailySettlementChannelRowDto {
  categoryCode?: string;
  category?: string;
  amount?: string;
  unit?: string;
}

export interface InpatientDailySettlementSummaryDto {
  dateRange?: string;
  totalIncome?: string;
  /** 药品合计金额（折后；西药/外购/中草药/中成药） */
  medicationTotalAmount?: string;
  receivableAmount?: string;
  discountAmount?: string;
  actualAmount?: string;
  wechatAmount?: string;
  alipayAmount?: string;
  onlineBankAmount?: string;
  cashAmount?: string;
  /** 应交现金（与现金渠道同口径） */
  cashDueAmount?: string;
  /** 医保统筹合计（各医保费用性质统筹代数和） */
  insuranceCompensationAmount?: string;
  /** 个人账户合计（各医保费用性质个人账户代数和） */
  insuranceAccountAmount?: string;
  /** 医保上传差额合计（零售−上传；勾稽项，不入总收入） */
  chsRetailUploadDiffAmount?: string;
  depositAmount?: string;
  /**
   * 出院人员预交金合计：窗内有出院结算的就诊之本就诊原交预交金之和
   * （不限日结窗、不与退款轧差；不入总收入；与期间预交费语义不同）
   */
  dischargedPatientDepositAmount?: string;
  /** 退预交金合计（多退；不入总收入） */
  depositRefundAmount?: string;
  /** 结算补收合计（结算渠道实付；非补预交金；不入总收入） */
  settleSupplementAmount?: string;
  refundTotal?: string;
  expenseNatureSummaries?: DailySettlementExpenseNatureSummaryDto[];
  summaryRows?: DailySettlementSummaryRowDto[];
}

/**
 * 住院日结患者分项块（只读统计；各块加总勾回合计；不影响交账）。
 */
export interface InpatientDailySettlementPatientSummaryDto {
  seqNo?: number;
  encounterId?: string;
  patientId?: string;
  patientName?: string;
  encounterBusNo?: string;
  wardName?: string;
  bedName?: string;
  /** 本就诊原交预交金合计（不限日结窗；页面/导出「期间预交费」） */
  stayDepositCollectedAmount?: string;
  summary?: InpatientDailySettlementSummaryDto;
}

export interface PreviewInpatientDailySettlementResponse {
  /** 待归档 payment 流水条数（含 0 元与收支抵净，不因净额排除）。 */
  paymentCount?: number;
  /** 待交账候选 payment 明细（弹窗勾选）。 */
  items?: DailySettlementHandoverPaymentItemDto[];
  rows?: InpatientDailySettlementChannelRowDto[];
  summary?: InpatientDailySettlementSummaryDto;
  /** 患者分项（只读；与 summary 同源口径按就诊拆分） */
  patientSummaries?: InpatientDailySettlementPatientSummaryDto[];
  /** 本次待交账合计上半区（仅未交账）。 */
  handoverRows?: DailySettlementHandoverChannelRowDto[];
  /** 本次待交账合计下半区（仅未交账）。 */
  handoverSummary?: DailySettlementHandoverSummaryDto;
  gapHardBlockEarliestAt?: string;
  gapHardBlockMessage?: string;
  gapSoftWarnCount?: number;
  practitionerIdsInWindow?: string[];
  practitionerOptions?: ApiOptionItem[];
}

/**
 * 预览响应透传（仅认嵌套 summary / patientSummaries）。
 */
export function normalizePreviewInpatientDailySettlementResponse(
  raw: PreviewInpatientDailySettlementResponse,
): PreviewInpatientDailySettlementResponse {
  return {
    paymentCount: raw.paymentCount,
    items: raw.items,
    rows: raw.rows,
    summary: raw.summary,
    patientSummaries: raw.patientSummaries,
    handoverRows: raw.handoverRows,
    handoverSummary: raw.handoverSummary,
    gapHardBlockEarliestAt: raw.gapHardBlockEarliestAt,
    gapHardBlockMessage: raw.gapHardBlockMessage,
    gapSoftWarnCount: raw.gapSoftWarnCount,
    practitionerIdsInWindow: raw.practitionerIdsInWindow,
    practitionerOptions: raw.practitionerOptions,
  };
}

export interface SubmitInpatientDailySettlementRequest {
  dateFrom: string;
  dateTo: string;
  cashierIds?: string[];
  orgId: string;
  locationId?: string;
  /** 勾选挂载的 payment 主键（string 保精度）。 */
  paymentIds: string[];
}

export interface SubmitInpatientDailySettlementResponse {
  settlementId?: string;
  busNo?: string;
  paymentCount?: number;
}

/** 加载住院日结页筛选项与默认结账日。 */
export async function loadInpatientDailySettlementPageInitApi() {
  return publicRequestClient.post<LoadInpatientDailySettlementPageInitResponse>(
    `${BASE}/loadInpatientDailySettlementPageInit`,
    {},
  );
}

/** 按日期窗与经办人查询日结汇总（含已交账）；paymentCount 仅统计未交账流水。 */
export async function previewInpatientDailySettlementApi(
  body: PreviewInpatientDailySettlementRequest,
) {
  return publicRequestClient.post<PreviewInpatientDailySettlementResponse>(
    `${BASE}/previewInpatientDailySettlement`,
    body,
    dailySettlementLongRequestConfig(),
  );
}

/** 导出住院日结患者分项 Excel（后端 POI 真 xlsx；与预览同筛）。 */
export interface ExportInpatientDailySettlementPatientResponse {
  fileName?: string;
  contentType?: string;
  body?: string;
  rowCount?: number;
}

export async function exportInpatientDailySettlementPatientSummariesApi(
  body: PreviewInpatientDailySettlementRequest,
) {
  return publicRequestClient.post<ExportInpatientDailySettlementPatientResponse>(
    `${BASE}/exportInpatientDailySettlementPatientSummaries`,
    body,
    dailySettlementLongRequestConfig(),
  );
}

/** 导出住院日结合计 Excel（后端 POI 真 xlsx；四列网格版式；与预览同筛）。 */
export interface ExportInpatientDailySettlementSummaryResponse {
  fileName?: string;
  contentType?: string;
  body?: string;
  rowCount?: number;
}

export async function exportInpatientDailySettlementSummaryApi(
  body: PreviewInpatientDailySettlementRequest,
) {
  return publicRequestClient.post<ExportInpatientDailySettlementSummaryResponse>(
    `${BASE}/exportInpatientDailySettlementSummary`,
    body,
    dailySettlementLongRequestConfig(),
  );
}

/** 确认住院交账并挂载未交账流水。 */
export async function submitInpatientDailySettlementApi(
  body: SubmitInpatientDailySettlementRequest,
) {
  return publicRequestClient.post<SubmitInpatientDailySettlementResponse>(
    `${BASE}/submitInpatientDailySettlement`,
    body,
    dailySettlementLongRequestConfig(),
  );
}

export interface PageInpatientCashierSettlementHistoryRequest {
  submittedFrom: string;
  submittedTo: string;
  pageIndex?: number;
  pageSize?: number;
}

export interface InpatientCashierSettlementHistoryItemDto {
  settlementId?: string;
  busNo?: string;
  submittedAt?: string;
  dateFrom?: string;
  dateTo?: string;
  practitionerIds?: string;
  submitterId?: string;
  submitterName?: string;
  approverId?: string;
  approverName?: string;
  approvedAt?: string;
  orgId?: string;
  orgName?: string;
  locationId?: string;
  locationName?: string;
  paymentCount?: number;
  totalIncome?: string | number;
  /** 是否可按挂载现算重打（非库存快照） */
  canReprintFromMounts?: boolean;
  statusEnum?: string;
  statusEnumText?: string;
}

export interface PageInpatientCashierSettlementHistoryResponse {
  items?: InpatientCashierSettlementHistoryItemDto[];
  total?: number;
  pageIndex?: number;
  pageSize?: number;
}

export interface LoadInpatientCashierSettlementVoucherResponse {
  settlementId?: string;
  busNo?: string;
  /** 按挂载 payment 现算的打印体 */
  mountedVoucher?: {
    schemaVersion?: number;
    cashierName?: string;
    settlementPeriodText?: string;
    rows?: InpatientDailySettlementChannelRowDto[];
    summary?: InpatientDailySettlementSummaryDto;
    /** 患者分项（挂载现算；可空） */
    patientSummaries?: InpatientDailySettlementPatientSummaryDto[];
    paymentIds?: string[];
  };
}

export interface WithdrawInpatientDailySettlementRequest {
  settlementId: string;
}

export interface WithdrawInpatientDailySettlementResponse {
  settlementId?: string;
  busNo?: string;
  statusEnum?: string;
}

/** 住院交账历史分页。 */
export async function pageInpatientCashierSettlementHistoryApi(
  body: PageInpatientCashierSettlementHistoryRequest,
) {
  return publicRequestClient.post<PageInpatientCashierSettlementHistoryResponse>(
    `${BASE}/pageInpatientCashierSettlementHistory`,
    body,
  );
}

/** 加载住院交账原单（历史重打：挂载现算）。 */
export async function loadInpatientCashierSettlementVoucherApi(settlementId: string) {
  return publicRequestClient.post<LoadInpatientCashierSettlementVoucherResponse>(
    `${BASE}/loadInpatientCashierSettlementVoucher`,
    { settlementId },
    dailySettlementLongRequestConfig(),
  );
}

/** 撤回待审住院交账（仅 SUBMITTED）。 */
export async function withdrawInpatientDailySettlementApi(
  body: WithdrawInpatientDailySettlementRequest,
) {
  return publicRequestClient.post<WithdrawInpatientDailySettlementResponse>(
    `${BASE}/withdrawInpatientDailySettlement`,
    body,
  );
}
