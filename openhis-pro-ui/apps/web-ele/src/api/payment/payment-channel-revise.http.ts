/**
 * 落账后改自付渠道 — POST /api/app/paymentChannelRevise/<method>
 */
import type {
  ListRevisableSelfPayChannelsRequest,
  ListRevisableSelfPayChannelsResponse,
  ReviseSelfPayChannelCodesRequest,
  ReviseSelfPayChannelCodesResponse,
} from './payment-channel-revise.types';

import { publicRequestClient } from '#/api/request';

const BASE = '/paymentChannelRevise';

/** 列出可改自付渠道行与目标下拉 */
export async function httpListRevisableSelfPayChannels(
  body: ListRevisableSelfPayChannelsRequest,
): Promise<ListRevisableSelfPayChannelsResponse> {
  return publicRequestClient.post<ListRevisableSelfPayChannelsResponse>(
    `${BASE}/listRevisableSelfPayChannels`,
    body,
  );
}

/** 提交改渠道（仅换 pay_enum） */
export async function httpReviseSelfPayChannelCodes(
  body: ReviseSelfPayChannelCodesRequest,
): Promise<ReviseSelfPayChannelCodesResponse> {
  return publicRequestClient.post<ReviseSelfPayChannelCodesResponse>(
    `${BASE}/reviseSelfPayChannelCodes`,
    body,
  );
}
