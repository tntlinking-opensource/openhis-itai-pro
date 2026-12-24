/** 与后端 OptionDto 对齐的手麻科室选项。 */
export interface SurgeryAnesthOrganizationOption {
  value?: string;
  label?: string;
  pyStr?: string;
  wbStr?: string;
}

/** 手麻工作站患者队列行（手术站 / 麻醉站共用；展示对齐护士站卡片主信息）。 */
export interface SurgeryAnesthWorkstationPatientQueueItemDto {
  encounterId?: string;
  /** 默认挂账账户（划价/执行回传）。 */
  accountId?: string;
  encounterBusNo?: string;
  statusEnum?: string;
  statusEnumText?: string;
  patientId?: string;
  patientName?: string;
  genderEnum?: string;
  genderEnumText?: string;
  ageText?: string;
  /** 身份证号（完整号；读模型未投影，由队列增补回填） */
  idCard?: string;
  /** 联系电话（读模型未投影，由队列增补回填） */
  phone?: string;
  organizationId?: string;
  organizationName?: string;
  wardId?: string;
  wardName?: string;
  /** 病房名称（床位上级 HOUSE）。 */
  houseName?: string;
  bedId?: string;
  bedName?: string;
  startTime?: string;
  /** 费用性质/合同展示名。 */
  contractDisplay?: string;
  /** 险种类别（310/390）。 */
  insutype?: string;
  /** 诊断摘要。 */
  diagnosisSummary?: string;
  attendingDoctorName?: string;
  primaryNurseName?: string;
  /** 账户余额展示模式（与护士站同口径）。 */
  accountBalanceDisplayMode?: string;
  /** 预交金净值。 */
  prepayNetBalance?: number | string;
  /** 待结算费用合计。 */
  pendingSettlementTotal?: number | string;
  /** 展示余额（现金户 − 待结算）。 */
  availableBalance?: number | string;
  accountBalance?: number | string;
  accountBalanceSummaryText?: string;
  accountBalanceSubText?: string;
  lowBalanceWarning?: boolean;
  paidAmount?: number | string;
}

/**
 * 手麻队列在院范围（与后端 SurgeryAnesthWorkstationStayScope 一致）。
 * 默认在科（不含待入科）；可切换查已离院。
 */
export type SurgeryAnesthStayScope = 'IN_HOSPITAL' | 'NOT_IN_HOSPITAL' | 'ALL';

/** 手麻工作站患者队列分页请求。 */
export interface PageSurgeryAnesthWorkstationPatientQueueRequest {
  pageNo: number;
  pageSize: number;
  keyword?: string;
  /** 勾选手麻科室；空=管辖内全部。 */
  organizationIds?: string[];
  /** true=全部患者；默认仅有手术（站别门槛不同）。 */
  includeAllPatients?: boolean;
  /**
   * 在院范围：IN_HOSPITAL=在科（默认，不含待入科）；
   * NOT_IN_HOSPITAL=已离院；ALL=在科∪离院。
   */
  stayScope?: SurgeryAnesthStayScope;
}

/** 手麻工作站患者队列分页响应。 */
export interface PageSurgeryAnesthWorkstationPatientQueueResponse {
  content: SurgeryAnesthWorkstationPatientQueueItemDto[];
  totalCount: number;
  pageNo: number;
  pageSize: number;
}
