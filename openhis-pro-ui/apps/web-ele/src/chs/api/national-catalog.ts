/**
 * 国家医保目录管理 — {@code POST /api/app/insuranceNationalCatalog/<method>}
 */
import type { Catalog1312FilterParams } from '#/chs/constants/catalog-1312-filter';
import type { ApiResponse } from '#/types/api-response';
import type { PageParams } from '#/types/api-response';

import { requestClient } from '#/api/request';
import { chsLongRequestConfig } from '#/chs/constants/request-timeout';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

const BASE = '/insuranceNationalCatalog';

export interface QueryNationalCatalogParams extends PageParams, Catalog1312FilterParams {
  contractBusNo: string;
  queryPlatformIfMiss?: boolean;
  sourceInfno?: string;
  dedupeByHilistCode?: boolean;
  aprvno?: string;
  spec?: string;
  /** 选码：排除平台已过期 */
  excludePlatformExpired?: boolean;
}

export interface NationalCatalogItem {
  id?: number | string;
  contractId?: number | string;
  listType?: string;
  hilistCode?: string;
  hilistName?: string;
  chrgitmLv?: string;
  lmtUsedFlag?: string;
  begndate?: string;
  enddate?: string;
  valiFlag?: string;
  pinyin?: string;
  sourceInfno?: string;
  updtTime?: string;
  spec?: string;
  dosform?: string;
  aprvno?: string;
  prodentpName?: string;
  /** 镜像 ⋈ overlay 合成后是否可选 */
  isSelectable?: boolean;
  /** 不可选原因 */
  unselectableReason?: string;
  noticeAvaliFlag?: string;
  noticeEndDate?: string;
  /** 局文限价上限 */
  priceUplmtAmt?: string;
  /** 1301 最小包装数量 */
  minPacCnt?: string;
  /** 1301 最小包装单位 */
  minPacunt?: string;
  /** 1301 最小制剂单位 */
  minPrepunt?: string;
  /** 1301 最小计价单位（限价口径） */
  minPrcunt?: string;
  /** 1305 计价单位 */
  medServPricUnit?: string;
  /** 1305 计价单位名称 */
  medServPricUnitName?: string;
  /** 1305 诊疗项目说明 */
  medServItemDesc?: string;
  /** 1305 诊疗除外内容 */
  medServExcluded?: string;
  /** 1305 诊疗项目内涵 */
  medServConnotation?: string;
  /** 1305 服务项目类别 */
  medServCategory?: string;
  /** 1305 项目说明 */
  medServProjNote?: string;
}

export interface Refresh1312Params extends Catalog1312FilterParams {
  contractBusNo: string;
  /** @deprecated 请用 platformPageNum；后端字段为 platformPageNum */
  pageNum?: number;
  /** @deprecated 请用 platformPageSize；后端字段为 platformPageSize */
  pageSize?: number;
  /** 1312 平台 page_num（缺省 1） */
  platformPageNum?: number;
  /** 1312 平台 page_size（缺省后端默认，通辽 ≤1000） */
  platformPageSize?: number;
}

/** 1312 出站结果：upsert 行数 + 本页平台行（直出确认，不必再查本地镜像） */
export interface Refresh1312Result {
  upsertCount: number;
  items: NationalCatalogItem[];
  platformPageNum: number;
  platformPageSize: number;
  hasMore: boolean;
}

export async function queryNationalCatalogPageApi(params: QueryNationalCatalogParams) {
  return requestClient.post<ApiResponse<unknown>>(`${BASE}/queryNationalCatalogPage`, params);
}

/** 分页查询国家目录（解析统一分页块） */
export async function pageNationalCatalogApi(params: QueryNationalCatalogParams) {
  const res = await queryNationalCatalogPageApi(params);
  return parsePagedRowsFromApiData<NationalCatalogItem>(res.data);
}

export async function refreshFromPlatform1312Api(
  params: Refresh1312Params,
): Promise<Refresh1312Result> {
  const res = await requestClient.post<ApiResponse<Refresh1312Result | number>>(
    `${BASE}/refreshFromPlatform1312`,
    params,
    chsLongRequestConfig(),
  );
  const data = res.data;
  // 兼容旧后端仅返回数字
  if (typeof data === 'number') {
    return {
      upsertCount: data,
      items: [],
      platformPageNum: params.platformPageNum ?? params.pageNum ?? 1,
      platformPageSize: params.platformPageSize ?? params.pageSize ?? 50,
      hasMore: false,
    };
  }
  const body = (data ?? {}) as Refresh1312Result;
  return {
    upsertCount: Number(body.upsertCount ?? 0),
    items: Array.isArray(body.items) ? body.items : [],
    platformPageNum: Number(body.platformPageNum ?? params.platformPageNum ?? 1),
    platformPageSize: Number(body.platformPageSize ?? params.platformPageSize ?? 50),
    hasMore: Boolean(body.hasMore),
  };
}
