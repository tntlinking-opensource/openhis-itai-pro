import type {
  CancelSkippedNurseStationOrderSlotsRequest,
  CancelSkippedNurseStationOrderSlotsResponse,
  ExecuteNurseStationOrdersRequest,
  ExecuteNurseStationOrdersResponse,
  ListNurseStationOrderExecuteForPrintRequest,
  ListNurseStationOrderExecuteRequest,
  ListNurseStationOrderExecuteResponse,
  SkipNurseStationOrderSlotsRequest,
  SkipNurseStationOrderSlotsResponse,
} from './inpatient-nurse-station-order-execute.types';

import { publicRequestClient } from '#/api/request';

/** 住院护士站 · 医嘱执行 */
const BASE = '/nurseStationOrderExecute';

/** 查询多选患者的医嘱执行列表（按 Tab、长临、截止时间筛选，无分页；展槽偏重，放宽超时） */
export async function httpListNurseStationOrderExecute(
  body: ListNurseStationOrderExecuteRequest,
): Promise<ListNurseStationOrderExecuteResponse> {
  return publicRequestClient.post<ListNurseStationOrderExecuteResponse>(
    `${BASE}/listNurseStationOrderExecute`,
    body,
    { timeout: 60_000 },
  );
}

/**
 * 打印中心专用：医嘱执行列表（含计划点下界 / 开嘱日区间）。
 * 与医嘱执行页 {@link httpListNurseStationOrderExecute} 契约隔离。
 */
export async function httpListNurseStationOrderExecuteForPrint(
  body: ListNurseStationOrderExecuteForPrintRequest,
): Promise<ListNurseStationOrderExecuteResponse> {
  return publicRequestClient.post<ListNurseStationOrderExecuteResponse>(
    `${BASE}/listNurseStationOrderExecuteForPrint`,
    body,
  );
}

/** 批量执行医嘱计划点（单批最多 50 槽位） */
export async function httpExecuteNurseStationOrders(
  body: ExecuteNurseStationOrdersRequest,
): Promise<ExecuteNurseStationOrdersResponse> {
  return publicRequestClient.post<ExecuteNurseStationOrdersResponse>(
    `${BASE}/executeNurseStationOrders`,
    body,
  );
}

/** 批量登记计划点不执行（单批最多 50 槽位） */
export async function httpSkipNurseStationOrderSlots(
  body: SkipNurseStationOrderSlotsRequest,
): Promise<SkipNurseStationOrderSlotsResponse> {
  return publicRequestClient.post<SkipNurseStationOrderSlotsResponse>(
    `${BASE}/skipNurseStationOrderSlots`,
    body,
  );
}

/** 批量取消不执行（单批最多 50 槽位；槽位回待执行） */
export async function httpCancelSkippedNurseStationOrderSlots(
  body: CancelSkippedNurseStationOrderSlotsRequest,
): Promise<CancelSkippedNurseStationOrderSlotsResponse> {
  return publicRequestClient.post<CancelSkippedNurseStationOrderSlotsResponse>(
    `${BASE}/cancelSkippedNurseStationOrderSlots`,
    body,
  );
}
