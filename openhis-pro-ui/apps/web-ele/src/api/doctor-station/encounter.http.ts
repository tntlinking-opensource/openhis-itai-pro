import type {
  AwaitHookCompleteDecisionRequest,
  AwaitHookCompleteDecisionResponse,
  CancelOutpatientReceptionRequest,
  CancelOutpatientReceptionResponse,
  CompleteOutpatientEncounterRequest,
  CompleteOutpatientEncounterResponse,
  PageOutpatientInfoForDoctorStationRequest,
  PageOutpatientInfoForDoctorStationResponse,
  StartOutpatientReceptionRequest,
  StartOutpatientReceptionResponse,
} from './encounter.types';

import { publicRequestClient } from '#/api/request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

/** 医生站：分页查询就诊患者列表（在诊 / 待诊队列） */
export async function httpPageOutpatientInfoForDoctorStation(
  body: PageOutpatientInfoForDoctorStationRequest,
): Promise<PageOutpatientInfoForDoctorStationResponse> {
  return publicRequestClient.post<PageOutpatientInfoForDoctorStationResponse>(
    '/doctorStationEncounterManage/pageOutpatientInfoForDoctorStation',
    body,
  );
}

/** 医生站：提交门诊接诊（计划态 → 就诊中） */
export async function httpStartOutpatientReception(
  body: StartOutpatientReceptionRequest,
): Promise<StartOutpatientReceptionResponse> {
  return publicRequestClient.post<StartOutpatientReceptionResponse>(
    '/doctorStationEncounterManage/startOutpatientReception',
    body,
  );
}

/** 医生站：门诊完诊（在诊 / 暂离 → 诊毕） */
export async function httpCompleteOutpatientEncounter(
  body: CompleteOutpatientEncounterRequest,
): Promise<CompleteOutpatientEncounterResponse> {
  return publicRequestClient.post<CompleteOutpatientEncounterResponse>(
    '/doctorStationEncounterManage/completeOutpatientEncounter',
    {
      encounterId: preserveApiIdForRequest(body.encounterId),
      operatorId: preserveApiIdForRequest(body.operatorId),
      completedAt: body.completedAt,
      summary: body.summary,
      approvedDecisionRequestId: body.approvedDecisionRequestId,
    },
  );
}

/**
 * 医生站：单次长等待 WPF 合规决策（HIS DeferredResult 推送终态）。
 *
 * @param body 待确认会话
 * @param timeoutMs 应 ≥ 剩余 TTL + 余量（默认 130s）
 */
export async function httpAwaitHookCompleteDecision(
  body: AwaitHookCompleteDecisionRequest,
  timeoutMs = 130_000,
): Promise<AwaitHookCompleteDecisionResponse> {
  return publicRequestClient.post<AwaitHookCompleteDecisionResponse>(
    '/cqsHookCompleteDecision/awaitDecision',
    {
      decisionRequestId: body.decisionRequestId,
      awaitToken: body.awaitToken,
    },
    { timeout: timeoutMs },
  );
}

/** 医生站：取消接诊（在诊/暂离/完诊 → 已挂号；医生同意后方可窗口退号） */
export async function httpCancelOutpatientReception(
  body: CancelOutpatientReceptionRequest,
): Promise<CancelOutpatientReceptionResponse> {
  return publicRequestClient.post<CancelOutpatientReceptionResponse>(
    '/doctorStationEncounterManage/cancelOutpatientReception',
    {
      encounterId: preserveApiIdForRequest(body.encounterId),
      operatorId: preserveApiIdForRequest(body.operatorId),
    },
  );
}
