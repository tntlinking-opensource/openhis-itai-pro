import type { ApiOptionItem, PageParams } from '#/types/api-response';

/** 加载退药页初始化元数据 */
export interface LoadInpatientReturnMedicineInitRequest extends PageParams {
  pageNo?: number;
  pageSize?: number;
}

export interface LoadInpatientReturnMedicineInitResponse {
  pharmacyOrganizationOptions?: ApiOptionItem[];
  wardOptions?: ApiOptionItem[];
  refundStatusOptions?: ApiOptionItem[];
}

/** 分页查询退药患者队列 */
export interface PageInpatientReturnPatientRequest extends PageParams {
  wardId?: string;
  /** PENDING=有待退；COMPLETED=仅已退且无待退 */
  queueTab?: 'COMPLETED' | 'PENDING';
  keyword?: string;
  /** 申请退药时间下限（含，退药单 generated created_at；收窄在院患者队列） */
  startDate?: null | string;
  /** 申请退药时间上限（含） */
  endDate?: null | string;
}

export interface InpatientReturnPatientRowDto {
  encounterId: string;
  patientName?: string;
  genderEnum?: string;
  genderEnumText?: string;
  age?: string;
  idCard?: string;
  wardName?: string;
  bedName?: string;
  encounterNo?: string;
  refundEnum?: string;
  refundEnumText?: string;
  /** 费用性质展示名（就诊优先合同名；空则前端回落自费） */
  contractDisplay?: string;
  /** 险种码：310 职工医保 / 390 居民医保 / 340 离休 */
  insutype?: string;
}

export interface PageInpatientReturnPatientResponse {
  pageNo?: number;
  pageSize?: number;
  totalCount?: number | string;
  rows?: InpatientReturnPatientRowDto[];
  content?: InpatientReturnPatientRowDto[];
}

/** 查询某就诊下退药明细 */
export interface GetInpatientReturnMedicineDetailRequest {
  encounterId: string;
  /** PENDING_REFUND | REFUNDED */
  refundStatus?: string;
  /** 申请退药时间下限（含）；空表示不按日收窄（在院期间全部） */
  startDate?: null | string;
  /** 申请退药时间上限（含） */
  endDate?: null | string;
}

export interface InpatientReturnMedicineDetailRowDto {
  dispenseId: string;
  /**
   * 汇总组内全部发放行 id；确认退药须全部展开提交。
   * 未汇总时与 dispenseId 单元素一致。
   */
  dispenseIds?: string[];
  requestId: string;
  itemId?: string;
  /** 药品业务编号 */
  itemBusNo?: string;
  itemName?: string;
  lotNumber?: string;
  /** 账单单价（汇总键；可空） */
  unitPrice?: number | string;
  /** 应退总价 */
  totalPrice?: number | string;
  quantity?: number | string;
  unitCode?: string;
  unitCodeText?: string;
  doctorName?: string;
  /** 申请退药人 */
  applicantName?: string;
  /** 申请退药时间（退药单生成 created_at） */
  applyTime?: null | string;
  refundEnum?: string;
  refundEnumText?: string;
  /** 驳回原因。仅已驳回行有值 */
  rejectReasonText?: string;
  serviceTable?: string;
  traceNo?: string;
  /** 退药发放业务单号（码上放心 116 上传键） */
  busNo?: string;
  selectable?: boolean;
}

export interface GetInpatientReturnMedicineDetailResponse {
  items?: InpatientReturnMedicineDetailRowDto[];
}

export interface InpatientReturnMedicineItemRequest {
  dispenseId: string;
  /** 退回时扫到的追溯码，有码批必填 */
  traceNo?: string;
}

export interface ConfirmInpatientMedicineReturnRequest {
  items: InpatientReturnMedicineItemRequest[];
  reason?: string;
}

export interface ConfirmInpatientMedicineReturnResponse {
  success?: boolean;
  message?: string;
}

/** 驳回待退药。原因必填。 */
export interface RejectInpatientMedicineReturnRequest {
  items: InpatientReturnMedicineItemRequest[];
  rejectReasonText: string;
}

export interface RejectInpatientMedicineReturnResponse {
  success?: boolean;
  message?: string;
}
