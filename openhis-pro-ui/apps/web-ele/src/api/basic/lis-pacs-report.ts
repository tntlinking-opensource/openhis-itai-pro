import type { ApiResponse } from '#/types/api-response';

import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

import { publicRequestClient } from '../request';

export interface LisPacsReportItem {
  serviceRequestId?: string;
  categoryEnum?: string;
  systemLabel?: string;
  activityBusNo?: string;
  activityName?: string;
  applyNo?: string;
  reportPdfUrl?: string;
  /** sent / failed / notSent */
  dispatchStatus?: string;
  authoredTime?: string;
}

/** 须由院点构建注入 VITE_ZXPLAT_PROJECT；产品默认不写死定点码 */
const SITE = String(import.meta.env.VITE_ZXPLAT_PROJECT ?? '').trim();
const BASE = `/${SITE.toLowerCase()}LisPacsReport`;

/** 按就诊列出 LIS/PACS 报告打开链接 */
export async function listLisPacsReportByEncounterApi(encounterId: number | string) {
  return publicRequestClient.post<ApiResponse<LisPacsReportItem[]>>(`${BASE}/listByEncounter`, {
    encounterId: preserveApiIdForRequest(encounterId),
  });
}
