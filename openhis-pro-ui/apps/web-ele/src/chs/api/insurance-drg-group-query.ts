/**
 * DRG/DIP/结算清单质控平台查询（insuranceDrgGroupQuery）。
 * 通辽：3604–3607；吉林/通辽均有 4104（病案首页菜单按省别分流）。
 */
import { publicRequestClient } from '#/api/request';

const BASE = '/insuranceDrgGroupQuery';

/** 平台查询统一出参（行 Map 透传） */
export interface DrgPlatformQueryResultDto {
  infno?: string;
  infcode?: string;
  success?: boolean;
  errMsg?: string;
  warnMsg?: string;
  rows?: Record<string, unknown>[];
  preSetlInvyEvtList?: Record<string, unknown>[];
  appyChkOpnnEvtList?: Record<string, unknown>[];
}

/** 3604 入参 */
export interface QueryDrg3604Params {
  contractBusNo: string;
  setlId?: string;
  psnNo?: string;
  appyChkSetlListId?: string;
}

/** 3605/3606/3607 分页入参 */
export interface QueryDrgGroupPageParams {
  contractBusNo: string;
  setlYm: string;
  setlId?: string;
  pageNum?: number;
  pageSize?: number;
}

/** 4104 入参 */
export interface QuerySettleQc4104Params {
  contractBusNo: string;
  setlYm: string;
  setlId?: string;
  psnNo?: string;
  pageNum?: number;
  pageSize?: number;
}

/** 【3604】DRG 申请审核意见和预结算基金分项查询 */
export async function queryAuditFund3604Api(params: QueryDrg3604Params) {
  return publicRequestClient.post<DrgPlatformQueryResultDto>(`${BASE}/queryAuditFund3604`, params);
}

/** 【3605】DRG 分组结果查询 */
export async function queryDrgGroup3605Api(params: QueryDrgGroupPageParams) {
  return publicRequestClient.post<DrgPlatformQueryResultDto>(`${BASE}/queryDrgGroup3605`, params);
}

/** 【3606】DIP 分组结果查询 */
export async function queryDipGroup3606Api(params: QueryDrgGroupPageParams) {
  return publicRequestClient.post<DrgPlatformQueryResultDto>(`${BASE}/queryDipGroup3606`, params);
}

/** 【3607】结算清单质控结果查询（分组付费章） */
export async function querySettleQc3607Api(params: QueryDrgGroupPageParams) {
  return publicRequestClient.post<DrgPlatformQueryResultDto>(`${BASE}/querySettleQc3607`, params);
}

/** 【4104】医疗保障基金结算清单质控结果查询 */
export async function querySettleQc4104Api(params: QuerySettleQc4104Params) {
  return publicRequestClient.post<DrgPlatformQueryResultDto>(`${BASE}/querySettleQc4104`, params);
}
