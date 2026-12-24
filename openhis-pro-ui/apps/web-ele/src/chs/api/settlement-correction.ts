/**
 * 医保冲正运维 — 对接 {@code POST /api/app/insuranceSettlementCorrection/<method>}
 */
import type { ApiResponse } from '#/types/api-response';
import type { PageParams } from '#/types/api-response';

import { requestClient } from '#/api/request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

const BASE = '/insuranceSettlementCorrection';

export interface QueryCorrectablePageParams extends PageParams {
  createdFrom: string;
  createdTo: string;
  /** 原交易编号；空=可冲正全集 */
  oinfno?: string;
  success?: boolean;
  msgid?: string;
  contractBusNo?: string;
  encounterBusNo?: string;
  patientName?: string;
  encounterId?: number | string;
  chrgBchno?: string;
  paymentDraftId?: number | string;
  settlementRecordId?: number | string;
  /** 默认 true：本页隐藏已冲正 */
  excludeCorrected?: boolean;
}

export interface CorrectableTxnRow {
  invokeLogId?: number | string;
  createdAt?: string;
  oinfno?: string;
  oinfname?: string;
  omsgid?: string;
  infcode?: string;
  success?: boolean;
  errMsg?: string;
  contractBusNo?: string;
  encounterId?: number | string;
  encounterBusNo?: string;
  patientName?: string;
  psnNo?: string;
  chrgBchno?: string;
  paymentDraftId?: number | string;
  settlementRecordId?: number | string;
  alreadyCorrected?: boolean;
  correctable?: boolean;
  uncorrectableReason?: string;
  riskHint?: string;
}

export interface CorrectTxnItemResult {
  invokeLogId?: number | string;
  omsgid?: string;
  oinfno?: string;
  success?: boolean;
  message?: string;
}

export interface CorrectTxnBatchResult {
  total?: number;
  successCount?: number;
  failCount?: number;
  items?: CorrectTxnItemResult[];
}

export async function queryCorrectablePageApi(params: QueryCorrectablePageParams) {
  return requestClient.post<ApiResponse<unknown>>(`${BASE}/queryCorrectablePage`, params);
}

export async function pageCorrectableTxnApi(params: QueryCorrectablePageParams) {
  const res = await queryCorrectablePageApi(params);
  return parsePagedRowsFromApiData<CorrectableTxnRow>(res.data);
}

export async function correctByInvokeLogIdsApi(invokeLogIds: Array<number | string>) {
  const res = await requestClient.post<ApiResponse<CorrectTxnBatchResult>>(
    `${BASE}/correctByInvokeLogIds`,
    { invokeLogIds },
  );
  return res.data ?? {};
}
