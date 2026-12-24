/** 可退账单行（加载可申请退费账单行） */
export interface RefundableChargeLineItemDto {
  paymentId: string;
  paymentBusNo?: string;
  paymentStatusEnum: string;
  paymentStatusEnumText?: string;
  chargeItemId: string;
  encounterId: string;
  serviceTable: string;
  serviceId: string;
  chargeItemStatusEnum: string;
  chargeItemStatusEnumText?: string;
  refundStatusText: string;
  itemDisplayName?: string;
  quantity?: null | number | string;
  /**
   * 申请拟退量（数量半退落库）；仅退款中行可能有值。
   * 空=整行拟退；有值且小于原量=数量半退。供撤销态只读回显。
   */
  requestedRefundQuantity?: null | number | string;
  /** 数量单位展示（如克/盒） */
  quantityUnit?: null | string;
  lineTotalAmount?: null | number | string;
  paymentGroupSortKey: string;
}

export interface ListRefundableChargeLinesForEncounterRequest {
  encounterId: string;
}

export interface ListRefundableChargeLinesForEncounterResponse {
  lines: RefundableChargeLineItemDto[];
}

export interface VerifyConsumableExecutionBeforeRefundRequest {
  encounterId: string;
  chargeItemIds: string[];
}

export interface VerifyConsumableExecutionBeforeRefundResponse {
  allowed: boolean;
  rejectReasonCode?: string;
}

/** 提交单行：支付锚点 + 收费行锚点 + 本单退费；数量半退可带拟退量 */
export interface RefundApplicationLineItemDto {
  paymentId: string;
  chargeItemId: string;
  /** true=拟退；false=项目半退整行保留重开 */
  refundForCurrentBill: boolean;
  /**
   * 数量半退拟退量；仅 refundForCurrentBill=true 有效。
   * 空=整行拟退；小于原量时剩余量由后端重开。
   */
  refundQuantity?: null | number | string;
}

export interface SubmitOutpatientRefundApplicationRequest {
  encounterId: string;
  lines: RefundApplicationLineItemDto[];
}

export interface SubmitOutpatientRefundApplicationResponse {
  success: boolean;
  refundingChargeItemCount: number;
}

/** 撤销退费提交行：支付锚点 + 收费行锚点 */
export interface CancelRefundApplicationLineItemDto {
  paymentId: string;
  chargeItemId: string;
}

export interface CancelOutpatientRefundApplicationRequest {
  encounterId: string;
  lines: CancelRefundApplicationLineItemDto[];
}

export interface CancelOutpatientRefundApplicationResponse {
  success: boolean;
  settledChargeItemCount: number;
}
