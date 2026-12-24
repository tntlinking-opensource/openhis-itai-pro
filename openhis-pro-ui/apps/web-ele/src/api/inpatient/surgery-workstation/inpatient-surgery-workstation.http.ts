import type {
  VerifyNurseStationOrdersRequest,
  VerifyNurseStationOrdersResponse,
} from '../nurse-station/inpatient-nurse-station-order-audit.types';
import type {
  CancelNurseStationOrderExecutionsRequest,
  CancelNurseStationOrderExecutionsResponse,
} from '../nurse-station/inpatient-nurse-station-order-cancel-execute.types';
import type {
  ExecuteNurseStationOrdersRequest,
  ExecuteNurseStationOrdersResponse,
} from '../nurse-station/inpatient-nurse-station-order-execute.types';
import type {
  PageSurgeryWorkstationPatientQueueRequest,
  PageSurgeryWorkstationPatientQueueResponse,
  SurgeryAnesthOrganizationOption,
} from './inpatient-surgery-workstation.types';

import { publicRequestClient } from '#/api/request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

const BASE = '/inpatientSurgeryWorkstation';

/**
 * 列出当前人员手麻科室（左侧筛选，类护士站病区）。
 */
export async function httpListSurgeryWorkstationOrganizations(): Promise<
  SurgeryAnesthOrganizationOption[]
> {
  const data = await publicRequestClient.post<unknown>(
    `${BASE}/listSurgeryAnesthOrganizations`,
    {},
    { timeout: 30_000 },
  );
  return Array.isArray(data) ? (data as SurgeryAnesthOrganizationOption[]) : [];
}

/**
 * 分页加载手术工作站患者队列（手麻科室勾选；默认仅有手术）。
 */
export async function httpPageSurgeryWorkstationPatientQueue(
  body: PageSurgeryWorkstationPatientQueueRequest,
): Promise<PageSurgeryWorkstationPatientQueueResponse> {
  const data = await publicRequestClient.post<unknown>(`${BASE}/pagePatientQueue`, body, {
    timeout: 60_000,
  });
  const parsed =
    parsePagedRowsFromApiData<PageSurgeryWorkstationPatientQueueResponse['content'][number]>(data);
  return {
    content: parsed.content,
    totalCount: parsed.totalCount,
    pageNo: parsed.pageNo,
    pageSize: parsed.pageSize,
  };
}

/**
 * 巡回校对手术本体（后端置 surgeryWorkstationVerify 后委派护士校对写核）。
 *
 * @param body 校对项
 */
export async function httpVerifySurgeryWorkstationOrders(
  body: VerifyNurseStationOrdersRequest,
): Promise<VerifyNurseStationOrdersResponse> {
  return publicRequestClient.post<VerifyNurseStationOrdersResponse>(
    `${BASE}/verifySurgeryOrders`,
    body,
  );
}

/**
 * 按就诊自动校对待校手术本体（执行页加载前；直查 ACTIVE，不经护士站列表）。
 *
 * @param body 就诊主键
 */
export async function httpVerifyPendingSurgeryWorkstationOrders(body: {
  encounterIds: string[];
}): Promise<VerifyNurseStationOrdersResponse> {
  return publicRequestClient.post<VerifyNurseStationOrdersResponse>(
    `${BASE}/verifyPendingSurgeryOrders`,
    body,
  );
}

/**
 * 巡回执行手术本体（后端置 surgeryWorkstationExecute 后委派护士执行写核）。
 *
 * @param body 执行槽位
 */
export async function httpExecuteSurgeryWorkstationOrders(
  body: ExecuteNurseStationOrdersRequest,
): Promise<ExecuteNurseStationOrdersResponse> {
  return publicRequestClient.post<ExecuteNurseStationOrdersResponse>(
    `${BASE}/executeSurgeryOrders`,
    body,
  );
}

/**
 * 巡回取消执行手术本体：取消执行对冲 + 校对退回草稿（对称一键校对并执行）。
 *
 * <p>勿再直调护士站 cancelNurseStationOrderExecutions，否则 SR 仍停留 VERIFIED，
 * 医生撤删会被 BR-IP-SUR-REVOKE-001 拦截。</p>
 *
 * @param body 就诊与净剩 COMPLETED procedureId（与护士站取消执行入参同构）
 */
export async function httpCancelExecuteSurgeryWorkstationOrders(
  body: CancelNurseStationOrderExecutionsRequest,
): Promise<CancelNurseStationOrderExecutionsResponse> {
  return publicRequestClient.post<CancelNurseStationOrderExecutionsResponse>(
    `${BASE}/cancelExecuteSurgeryOrders`,
    body,
  );
}
