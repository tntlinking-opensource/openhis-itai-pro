/**
 * 门诊医生站 · 日志 HTTP（AS-OP-DOR-012）。
 * POST /api/app/doctorStationOutpatientLog/{methodName}
 */
import type {
  GetOutpatientLogRequest,
  GetOutpatientLogResponse,
  SaveOutpatientLogRequest,
  SaveOutpatientLogResponse,
} from './outpatient-log.types';

import { publicRequestClient } from '#/api/request';

const BASE = '/doctorStationOutpatientLog';

/** IF-DOR-40：加载门诊日志（后端方法名 loadOutpatientLog，避免 get* 只读事务） */
export async function httpGetOutpatientLog(
  body: GetOutpatientLogRequest,
): Promise<GetOutpatientLogResponse> {
  return publicRequestClient.post<GetOutpatientLogResponse>(`${BASE}/loadOutpatientLog`, body);
}

/** IF-DOR-41：保存门诊日志 */
export async function httpSaveOutpatientLog(
  body: SaveOutpatientLogRequest,
): Promise<SaveOutpatientLogResponse> {
  return publicRequestClient.post<SaveOutpatientLogResponse>(`${BASE}/saveOutpatientLog`, body);
}
