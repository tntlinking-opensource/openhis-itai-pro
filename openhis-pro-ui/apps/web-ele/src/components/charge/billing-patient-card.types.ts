/**
 * 收费工作站患者卡片数据（门诊 / 住院收费列表共用）。
 */
export type BillingPatientChargeStatusCode = 'PLANNED' | 'REFUNDING' | 'SETTLED';

/** 卡片金额行语气：待收/可退偏警示，已结偏完成 */
export type BillingPatientFeeTone = 'pending' | 'refund' | 'settled' | 'muted';

/** 卡片底部费用摘要行（待收/已收/可退等） */
export interface BillingPatientFeeLine {
  /** 金额展示，含货币符，如 ¥486.50 */
  amountText: string;
  /** 标签，如 待收 / 已收 / 可退 */
  label: string;
  tone?: BillingPatientFeeTone;
}

export interface BillingPatientCardPatient {
  id: string;
  patientName: string;
  gender: string;
  /** 周岁等数值年龄（住院等场景） */
  age?: number;
  /** 门诊读模型等返回的年龄展示文案（优先于 age） */
  ageText?: string;
  medicalRecordNo?: string;
  /** 门诊就诊业务号（队列次要信息） */
  encounterBusNo?: string;
  insuranceType?: string;
  /** 险种码：310 职工医保 / 390 居民医保 / 340 离休 */
  insutype?: string;
  /** 不传则不展示卡片收费状态 */
  chargeStatus?: '已结算' | '待收费' | '待退费' | '已退费';
  /** 收费状态 code（逻辑判断用） */
  chargeStatusCode?: BillingPatientChargeStatusCode;
  /** 门诊：挂号科室；住院：科室或病区 */
  visitDepartment: string;
  /** 门诊：挂号时间；住院：入院时间 */
  visitTime: string;
  visitType?: 'inpatient' | 'outpatient';
  /** 门诊接诊医生；住院可为主管医生 */
  doctorName?: string;
  /** 住院号（住院收费时展示） */
  inpatientNo?: string;
  /** 体检等场景：个检/团检角标（如「个」「团」） */
  kindBadge?: string;
  /** 账户余额主文案（住院队列卡片） */
  accountBalanceSummary?: string;
  accountBalanceSub?: string;
  lowBalanceWarning?: boolean;
  /**
   * 费用摘要（门诊收银主视线）。
   * 有值时优先展示；住院账户余额仍走 accountBalance*。
   */
  feeLines?: BillingPatientFeeLine[];
}
