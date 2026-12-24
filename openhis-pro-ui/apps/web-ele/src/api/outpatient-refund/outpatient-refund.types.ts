/**
 * 门诊退费应用服务请求/响应类型（与后端 camelCase、Long→JSON 字符串约定一致）。
 */

import type { OptionDto } from '#/api/outpatient-registration';

/** 队列 Tab：`ALL` / `PENDING`（待退费）/ `SETTLED`（已退费，与后端 OutpatientRefundQueueTab 一致） */
export type OutpatientRefundQueueTabCode = 'ALL' | 'PENDING' | 'SETTLED';

/** 退费页初始化返回 */
export interface LoadOutpatientRefundPageInitResponse {
  chargeItemStatusOptions: OptionDto[];
  paymentChannelOptions?: OptionDto[];
}

/** 退费页初始化请求 */
export type LoadOutpatientRefundPageInitRequest = Record<string, never>;

/** 待退费患者队列行 */
export interface OutpatientRefundQueueRowDto {
  ageText?: null | string;
  chargeItemStatusSummary?: null | string;
  /** 费用性质展示名（优先医保账户合同，与收费队列同口径） */
  contractDisplay?: null | string;
  doctorName?: null | string;
  encounterBusNo?: null | string;
  encounterId: string;
  genderCode?: null | string;
  genderEnumText?: null | string;
  /** 医保险种码（310 职工 / 390 居民 / 340 离休） */
  insutype?: null | string;
  organizationName?: null | string;
  paidAmount?: null | number | string;
  patientId?: null | string;
  patientName: string;
  queueLabelCode: string;
  startTime?: null | string;
  totalAmount?: null | number | string;
}

/** 分页查询待退费队列请求 */
export interface PageOutpatientRefundQueueRequest {
  endDate?: null | string;
  keyword?: string;
  pageNo: number;
  pageSize: number;
  queueTabCode: string;
  startDate?: null | string;
}

/** 分页查询待退费队列响应（PagedResult：content + totalCount） */
export interface PageOutpatientRefundQueueResponse {
  content?: OutpatientRefundQueueRowDto[];
  pageNo?: number;
  pageSize?: number;
  total?: number | string;
  totalCount?: number | string;
}

/** 退费明细行角色：拟退 / 半退待重收 */
export type OutpatientRefundLineRole = 'RECHARGE' | 'REFUNDING';

/** 待执行退费明细行 */
export interface OutpatientRefundLineItemDto {
  chargeItemId: string;
  chargeItemStatusEnum: string;
  chargeItemStatusEnumText?: null | string;
  itemDisplayName?: null | string;
  /** REFUNDING=拟退；RECHARGE=半退保留待重收 */
  lineRoleEnum?: null | OutpatientRefundLineRole | string;
  /** 拟退额或重收额（数量半退已按量拆开） */
  lineTotalAmount?: null | number | string;
  paymentId?: null | string;
  /** 本行展示数量（拟退量 / 保留量） */
  quantityValue?: null | number | string;
  /** 数量单位展示（目录槽优先；与医生站可退行同口径） */
  quantityUnit?: null | string;
}

/** 按原支付分组的退费执行明细 */
export interface OutpatientRefundPaymentGroupDto {
  halfRefundOnPayment: boolean;
  /** 原支付落库渠道码（fin_payment_rec_detail.pay_enum 去重） */
  originalPayChannelCodes?: string[];
  /** 原支付方式展示文案（顿号分隔；不含 DISCOUNT） */
  originalPayChannelDisplayText?: null | string;
  paymentBusNo?: null | string;
  paymentId: string;
  paymentStatusEnum?: null | string;
  /**
   * 原支付收款人医务人员主键（enterer_id；历史 JSON 名 entererUserId）。
   */
  entererUserId?: null | string;
  /** 原支付收款人姓名（收费员） */
  collectorName?: null | string;
  /**
   * 待执行：保留/待重收行；已退费：再生叶（已重收）。
   */
  preservedLines: OutpatientRefundLineItemDto[];
  /**
   * 拟退/已退合计（refundingLines 金额和）。
   * 已退费半退=原支付冲退全额（含保留源）；净退=本字段−rechargeAmount。
   */
  refundableAmount: number | string;
  /** 待重收/已重收合计；无半退时为 0 */
  rechargeAmount?: null | number | string;
  /**
   * 待执行：拟退 REFUNDING；已退费：全部 REFUNDED 源行（含半退保留源，供回看冲退项目）。
   */
  refundingLines: OutpatientRefundLineItemDto[];
  /** 原支付医保个账金额 */
  ybAcctPay?: null | number | string;
  /** 原支付医保统筹金额 */
  ybFundPaySumamt?: null | number | string;
  /** 原支付自付渠道合计 */
  selfPayAmount?: null | number | string;
  /**
   * 原支付是否存在医保结算桥表事实（与后端 IF-REF-05 拆分同源）。
   * 半退进度文案须用本字段，禁止仅用统筹/个账金额猜测。
   */
  hadInsuranceSettlement?: boolean | null;
  /** 医保半退第一步已完成、第二步未做（款台点「重收」） */
  pendingHalfRefundRecharge?: boolean | null;
  /** 原支付费用性质合同主键（重收读卡/1101） */
  insuranceContractId?: null | string;
}

/** 加载就诊退费明细请求（与 OutpatientRefundQueueTab 一致） */
export interface LoadOutpatientRefundExecutionDetailRequest {
  encounterId: string;
  /** PENDING=待执行拟退；SETTLED=已退费只读；ALL=合并；缺省 PENDING */
  detailViewCode?: OutpatientRefundQueueTabCode | string;
}

/** 加载就诊待执行退费明细响应 */
export interface LoadOutpatientRefundExecutionDetailResponse {
  paymentGroups: OutpatientRefundPaymentGroupDto[];
}

/** 查询原支付落库渠道码请求 */
export interface ListOriginalPayChannelCodesRequest {
  paymentId: string;
}

/** 原支付按渠道汇总的实付（退号确认窗；与支付明细同源） */
export interface OriginalPayChannelAmountDto {
  amount?: null | number | string;
  payChannelCode?: null | string;
}

/** 执行前可退门禁请求 */
export interface VerifyRefundableBeforeExecutionRequest {
  encounterId: string;
  refundingChargeItemIds: string[];
}

/** 执行前可退门禁响应 */
export interface VerifyRefundableBeforeExecutionResponse {
  allowed: boolean;
  rejectReasonCode?: null | string;
}

/** 退款渠道实退拆分 */
export interface RefundPaymentDetailSubmitDto {
  amount: number | string;
  payChannelCode: string;
}

/** 按原支付执行门诊账单退费请求 */
export interface ExecuteOutpatientBillRefundByPaymentRequest {
  billDate?: null | string;
  clientRefundResult?: import('#/api/payment/payment.types').ClientRefundResultDto;
  encounterId: string;
  originalPaymentId: string;
  preservedNewChargeItemIds?: string[];
  refundingChargeItemIds: string[];
  /** 可选；服务端按原支付原路返回，前端可不传 */
  refundPaymentDetails?: RefundPaymentDetailSubmitDto[];
}

/** 按原支付执行门诊账单退费响应 */
export interface ExecuteOutpatientBillRefundByPaymentResponse {
  /** 自费半退：同事务已重开并再结算 */
  halfRefundExecuted?: boolean;
  /** 医保正式结算是否已撤销 */
  insuranceRevoked?: boolean;
  /**
   * 医保半退拆两步：本笔仅全退完成，须款台再点「重收」（系统自动重开+读卡收费）。
   */
  needManualRecharge?: boolean;
  /** 医保半退待重收保留源收费明细主键 */
  preservedSourceChargeItemIds?: string[];
  originalPaymentId?: string;
  reversePaymentId?: string;
  success: boolean;
}

/** 医保半退重收准备：仅自动重开待收 */
export interface PrepareOutpatientHalfRefundRechargeRequest {
  encounterId: string;
  originalPaymentId: string;
}

/** 医保半退重收准备响应 */
export interface PrepareOutpatientHalfRefundRechargeResponse {
  contractId?: null | string;
  originalPaymentId?: string;
  rechargedChargeItemIds?: string[];
  success: boolean;
}

/** 医保半退重收收口：确认收费成功后清标记+自动再发 */
export interface CompleteOutpatientHalfRefundRechargeRequest {
  encounterId: string;
  originalPaymentId: string;
  rechargedChargeItemIds: string[];
}

/** 医保半退重收收口响应 */
export interface CompleteOutpatientHalfRefundRechargeResponse {
  originalPaymentId?: string;
  success: boolean;
}

/** 半退保留行转账户响应 */
export interface SwitchPreservedChargeItemsAccountResponse {
  success: boolean;
}

/** 半退保留行转账户请求 */
export interface SwitchPreservedChargeItemsRequest {
  encounterId: string;
}
