/**
 * 病案卷宗 API（MrmsCaseRecordVolumeAppService）
 * 仅目录查询；纸面打印走前端 hiprint / Canvas，不再服务端出 PDF。
 */

import type { GetVolumeCatalogParams, VolumeCatalogDto } from './types';

import { publicRequestClient } from '#/api/request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

const BASE = '/mrmsCaseRecordVolume';

export async function getVolumeCatalogApi(params: GetVolumeCatalogParams) {
  return publicRequestClient.post<VolumeCatalogDto>(`${BASE}/getVolumeCatalog`, {
    caseRecordId: preserveApiIdForRequest(params.caseRecordId),
  });
}
