import type {
  PageAnesthesiaWorkstationPatientQueueRequest,
  PageAnesthesiaWorkstationPatientQueueResponse,
  SurgeryAnesthOrganizationOption,
} from './inpatient-anesthesia-workstation.types';

import { publicRequestClient } from '#/api/request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

const BASE = '/inpatientAnesthesiaWorkstation';

/**
 * 列出当前人员手麻科室（与手术站同源）。
 */
export async function httpListAnesthesiaWorkstationOrganizations(): Promise<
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
 * 分页加载麻醉工作站患者队列（默认仅巡回已校手术）。
 */
export async function httpPageAnesthesiaWorkstationPatientQueue(
  body: PageAnesthesiaWorkstationPatientQueueRequest,
): Promise<PageAnesthesiaWorkstationPatientQueueResponse> {
  const data = await publicRequestClient.post<unknown>(`${BASE}/pagePatientQueue`, body, {
    timeout: 60_000,
  });
  const parsed =
    parsePagedRowsFromApiData<PageAnesthesiaWorkstationPatientQueueResponse['content'][number]>(
      data,
    );
  return {
    content: parsed.content,
    totalCount: parsed.totalCount,
    pageNo: parsed.pageNo,
    pageSize: parsed.pageSize,
  };
}
