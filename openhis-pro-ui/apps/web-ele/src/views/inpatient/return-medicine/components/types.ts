/** 左侧住院退药患者队列行 */
export interface InpatientReturnMedicineQueuePatient {
  id: string;
  patientName: string;
  genderEnumText: string;
  ageLabel: string;
  hospitalizationNo: string;
  wardName: string;
  bedName: string;
  refundEnum: string;
  refundEnumText: string;
  /** 费用性质展示名（队列 contractDisplay；卡片底栏胶囊） */
  feeNatureLabel?: string;
  /** 险种码：310 职工医保 / 390 居民医保 / 340 离休 */
  insutype?: string;
}

/** 退药明细表格行（后端已按申请日+药品 id+批号+单价汇总） */
export interface InpatientReturnMedicineDetailRow {
  id: string;
  /** 代表发放行 id（汇总时为首条） */
  dispenseId: string;
  /** 汇总组内全部发放行 id；确认退药须全部展开 */
  dispenseIds: string[];
  requestId: string;
  /** 药品业务编号 */
  itemBusNo: string;
  itemName: string;
  lotNumber: string;
  quantity: string;
  unitText: string;
  /** 账单单价展示 */
  unitPriceText: string;
  /** 应退总价展示 */
  totalPriceText: string;
  doctorName: string;
  /** 申请退药人 */
  applicantName: string;
  /** 申请退药时间原文（用于按日分块） */
  applyTime: string;
  /** 申请退药自然日 YYYY-MM-DD */
  applyDayKey: string;
  refundEnum: string;
  refundEnumText: string;
  /** 驳回原因。仅已驳回行有值 */
  rejectReasonText: string;
  traceNo: string;
  /** 退药发放业务单号（码上放心 116） */
  busNo: string;
  selectable: boolean;
}

/** 按申请退药自然日分块的明细块 */
export interface InpatientReturnMedicineDayBlock {
  /** 自然日键 YYYY-MM-DD；无时间时为 empty */
  dayKey: string;
  /** 块标题，如 2026-10-20 */
  title: string;
  rows: InpatientReturnMedicineDetailRow[];
}
