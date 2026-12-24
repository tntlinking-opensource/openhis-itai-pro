/**
 * 落账后改自付渠道 — 与 PaymentChannelReviseAppService 契约对齐。
 */

export interface ListRevisableSelfPayChannelsRequest {
  /** 支付主单主键（字符串防 Long 精度丢失） */
  paymentId: string;
}

export interface RevisableSelfPayChannelRowDto {
  detailId?: string;
  payChannelCode?: string;
  payChannelDisplay?: string;
  amount?: number | string;
}

export interface PayChannelOptionDto {
  sort?: number;
  value?: string;
  label?: string;
}

export interface ListRevisableSelfPayChannelsResponse {
  paymentId?: string;
  reviseEnabled?: boolean;
  reviseBlockedReason?: string;
  rows?: RevisableSelfPayChannelRowDto[];
  payChannelOptions?: PayChannelOptionDto[];
}

export interface ReviseSelfPayChannelItemRequest {
  detailId: string;
  payChannelCode: string;
}

export interface ReviseSelfPayChannelCodesRequest {
  paymentId: string;
  items: ReviseSelfPayChannelItemRequest[];
}

export interface ReviseSelfPayChannelCodesResponse {
  paymentId?: string;
  revisedCount?: number;
}
