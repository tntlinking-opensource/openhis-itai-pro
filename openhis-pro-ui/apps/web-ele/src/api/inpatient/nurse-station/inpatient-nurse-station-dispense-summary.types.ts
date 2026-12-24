import type { PageParams } from '#/types/api-response';

/** 中西药 Tab：west 西药 / tcm 中药 */
export type NurseStationDispenseSummaryMedicineCategoryTab = 'tcm' | 'west';

/** 长临筛选：全部 / 长期 / 临时 */
export type NurseStationDispenseSummaryTherapyFilter = 'all' | 'long' | 'temp';

/** 分页查询待汇总明细 */
export interface PagePendingDispenseSummaryLinesRequest extends PageParams {
  encounterIds: string[];
  medicineCategoryTab: NurseStationDispenseSummaryMedicineCategoryTab;
  therapyFilter: NurseStationDispenseSummaryTherapyFilter;
  queryDeadline?: string;
  /**
   * 麻醉申请范围（与后端 BR-IP-SUM-018 对齐）：
   * true=仅麻醉申请药品（申请单号 AA 前缀）；false/不传=排除麻醉申请药品。
   * 无类目 25 / 同单号池兼容。
   */
  anesthesiaApplyOnly?: boolean;
  /** 麻醉工作站：按手麻科室可见，不依赖护士病区岗 */
  surgeryAnesthWorkstationScope?: boolean;
}

/** 待汇总明细 · 可勾选时间点 */
export interface NurseStationDispenseSummaryTimePointDto {
  dispenseId?: string;
  procedureId?: string;
  /** 计划发药时刻（逻辑锚：勾选/截止/归组） */
  plannedDispenseTime?: string;
  /** 实际执行时刻（领药时间列展示优先；无则回落 plannedDispenseTime） */
  recordedTime?: string;
  quantity?: number | string;
  unitCode?: string;
  unitCodeText?: string;
  chargeUnitPrice?: number | string;
}

/** 待汇总明细 · 医嘱行 */
export interface NurseStationDispenseSummaryOrderRowDto {
  medReqId?: string;
  medicationId?: string;
  medicationName?: string;
  specificationText?: string;
  groupId?: string;
  therapyEnum?: string;
  therapyEnumText?: string;
  dosageInstruction?: string;
  methodCode?: string;
  methodCodeText?: string;
  frequencyCode?: string;
  frequencyCodeText?: string;
  locationId?: string;
  locationName?: string;
  timePoints?: NurseStationDispenseSummaryTimePointDto[];
}

/** 待汇总明细 · 就诊分组 */
export interface NurseStationDispenseSummaryPatientGroupDto {
  encounterId?: string;
  patientId?: string;
  patientName?: string;
  bedDisplay?: string;
  orderRows?: NurseStationDispenseSummaryOrderRowDto[];
}

/** 分页查询待汇总明细响应 */
export interface PagePendingDispenseSummaryLinesResponse {
  pageNo?: number;
  pageSize?: number;
  totalCount?: number;
  total?: number;
  patientGroups?: NurseStationDispenseSummaryPatientGroupDto[];
}

/** 分页查询汇总单头 */
export interface PageMedicationSummarySlipHeadersRequest extends PageParams {
  purposeLocationId?: string;
  /**
   * 制单时段下界（occurrence_time），须 YYYY-MM-DD HH:mm:ss；
   * 与 endDate 皆空时后端默认当天。
   */
  startDate?: string;
  /**
   * 制单时段上界（occurrence_time），须 YYYY-MM-DD HH:mm:ss；
   * 与 startDate 皆空时后端默认当天。
   */
  endDate?: string;
  keyword?: string;
  /** 麻醉工作站：按选中就诊收窄汇总单 */
  encounterIds?: string[];
  anesthesiaApplyOnly?: boolean;
  surgeryAnesthWorkstationScope?: boolean;
}

/** 汇总单头 */
export interface NurseStationDispenseSummarySlipHeaderDto {
  busNo?: string;
  applyTime?: string;
  dispenseTime?: string;
  purposeLocationId?: string;
  purposeLocationName?: string;
  /** 申领人登录科室名（与 applicantDepartmentName 同源） */
  requestingDepartmentName?: string;
  applicantId?: string;
  applicantName?: string;
  /** 申领科室（点汇总/发送的申请方登录科室；历史单可回落病区） */
  applicantDepartmentName?: string;
  receiverId?: string;
  receiverName?: string;
  supplyStatusEnum?: string;
  supplyStatusEnumText?: string;
  deliveryStatusEnum?: string;
  deliveryStatusEnumText?: string;
}

/** 分页查询汇总单头响应（rows 与 PagedResult.content 同源） */
export interface PageMedicationSummarySlipHeadersResponse {
  pageNo?: number;
  pageSize?: number;
  totalCount?: number;
  total?: number;
  rows?: NurseStationDispenseSummarySlipHeaderDto[];
  content?: NurseStationDispenseSummarySlipHeaderDto[];
}

/** 查询汇总单合并明细 */
export interface GetMedicationSummarySlipDetailRequest {
  summaryNo: string;
  /** 麻醉站列表可选；详情登录科室门控不依赖 */
  encounterIds?: string[];
  /** 麻醉站：按当前登录科室（制单科室）旁路病区岗，不依赖护士病区岗 */
  surgeryAnesthWorkstationScope?: boolean;
}

/** 汇总单合并明细行 */
export interface NurseStationDispenseSummarySlipLineDto {
  supplyRequestId?: string;
  itemId?: string;
  medicationName?: string;
  specificationText?: string;
  itemQuantity?: number | string;
  unitCode?: string;
  unitCodeText?: string;
  /** 满包整数 + 拆零余量展示（如 1盒1片） */
  displayQuantityText?: string;
  unitPrice?: number | string;
  totalPrice?: number | string;
}

/** 查询汇总单合并明细响应 */
export interface GetMedicationSummarySlipDetailResponse {
  summaryNo?: string;
  header?: NurseStationDispenseSummarySlipHeaderDto;
  lines?: NurseStationDispenseSummarySlipLineDto[];
}

/** 查询汇总单摆药明细（按患者） */
export interface GetMedicationSummarySlipPatientDetailRequest {
  summaryNo: string;
  /** 麻醉站列表可选；详情登录科室门控不依赖 */
  encounterIds?: string[];
  /** 麻醉站：按当前登录科室旁路病区岗，不依赖护士病区岗 */
  surgeryAnesthWorkstationScope?: boolean;
}

/** 摆药单查询 · 同 medReqId 合并后药品行 */
export interface NurseStationDispenseSummaryPatientPickupLineDto {
  medReqId?: string;
  medicationId?: string;
  medicationName?: string;
  specificationText?: string;
  itemQuantity?: number | string;
  unitCode?: string;
  unitCodeText?: string;
  /** 满包整数 + 拆零余量展示（如 1盒1片） */
  displayQuantityText?: string;
  dosageInstruction?: string;
  methodCode?: string;
  methodCodeText?: string;
  frequencyCode?: string;
  frequencyCodeText?: string;
}

/** 摆药单查询 · 患者分组 */
export interface NurseStationDispenseSummaryPatientPickupGroupDto {
  encounterId?: string;
  patientId?: string;
  patientName?: string;
  bedDisplay?: string;
  lines?: NurseStationDispenseSummaryPatientPickupLineDto[];
}

/** 查询汇总单摆药明细响应 */
export interface GetMedicationSummarySlipPatientDetailResponse {
  summaryNo?: string;
  header?: NurseStationDispenseSummarySlipHeaderDto;
  patientGroups?: NurseStationDispenseSummaryPatientPickupGroupDto[];
}

/** 汇总保存 · 勾选发放行 */
export interface CreateMedicationSummaryDispenseItemDto {
  dispenseId: string;
  encounterId: string;
}

/** 汇总保存 */
export interface CreateMedicationSummaryRequest {
  dispenseItems: CreateMedicationSummaryDispenseItemDto[];
  surgeryAnesthWorkstationScope?: boolean;
}

/** 汇总保存响应 */
export interface CreateMedicationSummaryResponse {
  summaryNos?: string[];
  message?: string;
}

/** 发送汇总领药单 */
export interface SubmitMedicationSummaryRequest {
  summaryNos: string[];
}

/** 发送汇总领药单响应 */
export interface SubmitMedicationSummaryResponse {
  summaryNos?: string[];
  message?: string;
}

/** 撤销待发送汇总领药单 */
export interface CancelMedicationSummaryRequest {
  summaryNos: string[];
}

/** 撤销汇总领药单响应 */
export interface CancelMedicationSummaryResponse {
  summaryNos?: string[];
  message?: string;
}

/** 按患者查询取消执行退药清单（IF-IP-SUM-10） */
export interface ListCancelExecuteReturnMedicineLinesRequest {
  encounterIds: string[];
  medicineCategoryTab: NurseStationDispenseSummaryMedicineCategoryTab;
  /**
   * 取消执行时段下界（CANCEL recorded_time），须 YYYY-MM-DD HH:mm:ss；
   * 与 endDate 皆空时后端默认当天。
   */
  startDate?: string;
  /**
   * 取消执行时段上界（CANCEL recorded_time），须 YYYY-MM-DD HH:mm:ss；
   * 与 startDate 皆空时后端默认当天。
   */
  endDate?: string;
  anesthesiaApplyOnly?: boolean;
  surgeryAnesthWorkstationScope?: boolean;
}

/** 取消执行退药明细行 */
export interface NurseStationCancelExecuteReturnLineDto {
  dispenseId?: string;
  medReqId?: string;
  medicationId?: string;
  medicationName?: string;
  specificationText?: string;
  quantity?: number | string;
  unitCode?: string;
  unitCodeText?: string;
  refundStatusEnum?: string;
  refundStatusEnumText?: string;
  /** 已驳回时的驳回原因；待退、已退为空 */
  rejectReasonText?: string;
  locationId?: string;
  locationName?: string;
  procedureId?: string;
  /** 取消执行人 / 退药人主键 */
  cancelOperatorId?: string;
  /** 取消执行人 / 退药人姓名 */
  cancelOperatorName?: string;
  /** 取消执行时间点时刻（occurrence_time） */
  cancelOccurrenceTime?: string;
  /** 退药总价（原执行账单绝对值） */
  totalPrice?: number | string;
}

/** 取消执行退药 · 按就诊（单患者）分组 */
export interface NurseStationCancelExecuteReturnPatientGroupDto {
  encounterId?: string;
  patientId?: string;
  patientName?: string;
  bedDisplay?: string;
  returnLines?: NurseStationCancelExecuteReturnLineDto[];
}

/** 取消执行退药清单响应 */
export interface ListCancelExecuteReturnMedicineLinesResponse {
  patientGroups?: NurseStationCancelExecuteReturnPatientGroupDto[];
}
