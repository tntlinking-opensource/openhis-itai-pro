/**
 * 住院结算：`/inpatientSettle` 请求与响应类型（camelCase，与后端 DTO 一致；Long 主键用 string）。
 */

import type { OptionDto } from '#/api/inpatient-registration';
import type { ChargeDiscountCashierPackageOption } from '#/api/outpatient-charge/outpatient-charge.types';
import type { PageApiResponse, PageParams } from '#/types/api-response';

/** 结算队列页签：`PENDING_SETTLE` / `SETTLED` */
export type InpatientSettleQueueTabCode = 'PENDING_SETTLE' | 'SETTLED';

/** 费用呈现：`DETAIL` / `SUMMARY` */
export type InpatientSettlePresentationMode = 'DETAIL' | 'SUMMARY';

/** 结算页初始化响应 */
export interface LoadInpatientSettlePageInitResponse {
  defaultPresentationMode: string;
  defaultSettleQueueTab: string;
  paymentChannelOptions: OptionDto[];
  presentationModeOptions: OptionDto[];
  settleQueueTabOptions: OptionDto[];
  /** 是否已配置 ACTIVE 打折内容；false 时不展示折扣控件 */
  discountFeatureEnabled?: boolean;
  /** ACTIVE 折扣套餐（折率+金额） */
  discountPackages?: ChargeDiscountCashierPackageOption[];
}

/** 结算患者队列分页请求 */
export interface PageInpatientSettleQueueRequest extends PageParams {
  admissionDate?: string;
  keyword?: string;
  settleQueueTab?: InpatientSettleQueueTabCode | string;
}

/** 结算患者队列行 */
export interface InpatientSettleQueueItemDto {
  accountBalance?: null | number | string;
  accountBalanceDisplayMode?: string;
  accountBalanceSubText?: string;
  accountBalanceSummaryText?: string;
  availableBalance?: null | number | string;
  lowBalanceWarning?: boolean;
  ageText?: string;
  attendingDoctorName?: string;
  bedName?: string;
  contractDisplay?: string;
  /** 险种码：310 职工医保 / 390 居民医保 / 340 离休 */
  insutype?: string;
  contractId?: string;
  encounterBusNo: string;
  encounterId: string;
  genderEnum?: string;
  genderEnumText?: string;
  lastSettleTime?: string;
  organizationName?: string;
  patientId: string;
  patientName: string;
  pendingSettlementTotal?: null | number | string;
  startTime?: string;
  statusEnum: string;
  statusEnumText: string;
  wardName?: string;
}

/** 结算患者队列分页响应 */
export type PageInpatientSettleQueueResponse = PageApiResponse<InpatientSettleQueueItemDto>;

/** 结算摘要请求（IF-IP-STL-03；选中患者后加载） */
export interface LoadInpatientSettleSummaryRequest {
  encounterId: string;
  patientId: string;
  selectedChargeItemIds?: string[];
}

/** 结算摘要响应 */
export interface LoadInpatientSettleSummaryResponse {
  accountBalanceDisplayMode?: string;
  accountBalanceSubText?: string;
  accountBalanceSummaryText?: string;
  attendingDoctorName?: string;
  availableBalance?: number | string;
  /**
   * 差额提示：库内余额 − 选中合计（调试保留；UI 主路径勿当应付）。
   */
  balanceHint: number | string;
  bedName?: string;
  /** 渠道实付 C 预估（自费摘要；医保挂账户时为空，须预结算） */
  channelPayable?: null | number | string;
  /** 预交金冲抵 O 预估 */
  depositOffsetAmount?: null | number | string;
  /** 轧差分支 R1～R7（自费预估） */
  depositSettleRuleCode?: null | string;
  displayAccountBalance: number | string;
  lowBalanceWarning?: boolean;
  encounterBusNo: string;
  encounterId: string;
  organizationName?: string;
  patientId: string;
  patientName: string;
  pendingSettlementTotal: number | string;
  /** 个人现金应付 P 预估（自费≈选中合计；医保须预结算） */
  personalCashPayable?: null | number | string;
  /** 是否全额退预交金预估 */
  prepayFullRefund?: boolean | null;
  prepayNetBalance: number | string;
  /** 应退预交金预估 */
  prepayRefundAmount?: null | number | string;
  selectedTotal: number | string;
  statusEnum: string;
  statusEnumText: string;
  wardName?: string;
}

/** 结算专用费用查询请求 */
export interface QueryInpatientSettleChargesRequest {
  chargeDateFrom?: string;
  chargeDateTo?: string;
  encounterId: string;
  patientId: string;
  presentationMode: InpatientSettlePresentationMode | string;
}

/** 待结算费用明细行 */
export interface InpatientSettleChargeLineDto {
  categoryCode?: string;
  categoryDisplay?: string;
  chargeItemId: string;
  /** 医保等级 code */
  chrgitmLv?: null | number | string;
  /** 医保等级展示（甲类/乙类/丙类） */
  chrgitmLvText?: string;
  itemName?: string;
  lineAmount: number | string;
  occurrenceTime?: string;
  /**
   * 冲销留痕负向行（取消执行已核发 / 划价冲销等）；收银台标「冲销」
   */
  offsetChargeLine?: boolean;
  quantityUnit?: string;
  quantityValue?: null | number | string;
  selected: boolean;
  sourceText?: string;
  specText?: string;
  statusEnum: string;
  statusEnumText?: string;
  unitPrice?: null | number | string;
}

/** 费用大类汇总行 */
export interface InpatientSettleCategorySummaryDto {
  amount: number | string;
  categoryCode: string;
  categoryDisplay: string;
  lineCount: number;
}

/** 结算专用费用查询响应 */
export interface QueryInpatientSettleChargesResponse {
  categories?: InpatientSettleCategorySummaryDto[];
  defaultSelectAll: boolean;
  encounterId: string;
  lines?: InpatientSettleChargeLineDto[];
  pendingSettlementTotal: number | string;
  presentationMode: string;
}

/** 住院预结算请求 */
export interface PreSettleInpatientChargesRequest {
  acctUsedFlag?: string;
  chargeItemIds: string[];
  contractId?: string;
  encounterId: string;
  insuplcAdmdvs?: string;
  insutype?: string;
  patientId: string;
  psnNo?: string;
  psnSetlway?: string;
  settleMode?: string;
  ybCardInfo?: string;
  ybMediumType?: string;
  /** 医护站无卡试算：不读卡，后端复用入院参保信息 */
  cardlessTrial?: boolean;
  /** 款员折扣率 (0,1]；未选折扣勿传 */
  cashierDiscountRate?: number;
  /** 折扣套餐编号；有折扣时必填 */
  discountPackageBusNo?: string;
  /** 款员优惠额（元）；金额类时传；未选折扣勿传 */
  cashierDiscountAmount?: number;
}

/** 住院费用明细单批上传请求（2301 进度条） */
export interface UploadInpatientFeeDetailsBatchRequest {
  acctUsedFlag?: string;
  chargeItemIds: string[];
  contractId?: string;
  encounterId: string;
  insuplcAdmdvs?: string;
  insutype?: string;
  /** 上批返回的平台就诊 ID；首批可空 */
  mdtrtId?: string;
  patientId: string;
  psnNo?: string;
  psnSetlway?: string;
  settleMode?: string;
  ybCardInfo?: string;
  ybMediumType?: string;
  /** 医护站无卡试算：不读卡 */
  cardlessTrial?: boolean;
}

/** 住院费用明细单批上传响应 */
export interface UploadInpatientFeeDetailsBatchResponse {
  batchUploaded: number;
  done: boolean;
  mdtrtId?: string;
  remainingAfter: number;
}

/** 住院平台在院对齐请求 */
export interface AlignInpatientPlatformVisitRequest {
  contractId: string;
  encounterId: string;
  insuplcAdmdvs?: string;
  patientId: string;
  psnNo: string;
}

/** 住院平台在院对齐响应 */
export interface AlignInpatientPlatformVisitResponse {
  advice?: string;
  localMdtrtId?: string;
  mismatchCode?: string;
  platformInHospitalMdtrtIds?: string[];
  repaired?: boolean;
  repairSummary?: string;
}

/** 医保出院预交金原路退计划项 */
export interface InpatientPrepayRefundPlanItemDto {
  amount: number | string;
  originalPaymentId?: string;
  payChannelCode?: string;
  requiresClientRefund?: boolean;
}

/** 住院预结算响应 */
export interface PreSettleInpatientChargesResponse {
  /**
   * 渠道实付 C（确认 `paymentDetails` 合计须等于本值；C=0 可空明细）。
   * 不再表示「自费少补 / 医保全额」双语义。
   */
  displayAmount?: null | number | string;
  /** 预交金冲抵额 O */
  depositOffsetAmount?: null | number | string;
  /** 轧差分支 R1～R7 */
  depositSettleRuleCode?: null | string;
  insurancePreSettled?: boolean;
  paymentDraftId: string;
  /** 个人现金应付 P（结算主单金额；医保=psnCashPay，自费=本批应收） */
  personalCashPayable?: null | number | string;
  /** 是否全额退清预交金 D（R4 / R6 含银联） */
  prepayFullRefund?: boolean | null;
  /** 库内预交金余额 D */
  prepayNetBalance?: null | number | string;
  /** 应退预交金金额（R3=D−P；R4/R6=D；R1/R2=0） */
  prepayRefundAmount?: null | number | string;
  /** 预交金是否够用（D≥P） */
  prepaySufficient?: boolean;
  /** 出院原路退预交金拆分计划（自费/医保共用） */
  prepayRefundPlan?: InpatientPrepayRefundPlanItemDto[];
  previewText?: string;
  receivableTotal: number | string;
  settlementComposition?: string;
  settleMode?: string;
  /** 本次医保个账支出（含共济，不是余额） */
  ybAcctPay?: null | number | string;
  /** 家庭共济支出（已含在 ybAcctPay） */
  ybAcctMulaidPay?: null | number | string;
  /** 医保个账余额（支付前本人账户） */
  ybBalc?: null | number | string;
  ybActPayDedc?: null | number | string;
  ybCvlservFlag?: null | string;
  ybCvlservPay?: null | number | string;
  ybFundPaySumamt?: null | number | string;
  ybFulamtOwnpayAmt?: null | number | string;
  ybHifpPay?: null | number | string;
  ybInscpScpAmt?: null | number | string;
  ybMedfeeSumamt?: null | number | string;
  ybOthPay?: null | number | string;
  ybOverlmtSelfpay?: null | number | string;
  ybPreselfpayAmt?: null | number | string;
  ybPreSettleId?: string;
  ybPsnCashPay?: null | number | string;
  /** 企业补充（hifes_pay；只读报销详情） */
  ybHifesPay?: null | number | string;
  /** 居民大病（hifmi_pay；只读报销详情） */
  ybHifmiPay?: null | number | string;
  /** 职工大额（hifob_pay；只读报销详情） */
  ybHifobPay?: null | number | string;
  /** 医疗救助（maf_pay；只读报销详情） */
  ybMafPay?: null | number | string;
  /** 伤残保障（hifdm_pay；只读报销详情） */
  ybHifdmPay?: null | number | string;
  /** 个人负担总金额（只读报销详情） */
  ybPsnPartAmt?: null | number | string;
  /** 医院负担金额（只读报销详情） */
  ybHospPartAmt?: null | number | string;
  /**
   * 行级基金报销估算（2301 分割权重分摊 fund_pay；仅参考）。
   * 确认结算窗按 chargeItemId 合并到费用明细展示「报销(估)」。
   */
  lineEstimates?: InpatientPreSettleLineEstimateDto[];
}

/** 住院预结算行级基金报销估算（IF-IP-STL-05；仅参考） */
export interface InpatientPreSettleLineEstimateDto {
  chargeItemId: string;
  /** 行级基金报销估算金额（参考） */
  estimatedFundPay?: null | number | string;
  /** 行级基金报销估算比例（参考） */
  estimatedFundRatio?: null | number | string;
  /** 2301 全自费金额合计 */
  ybFulamtOwnpayAmt?: null | number | string;
  /** 2301 符合政策范围金额合计 */
  ybInscpScpAmt?: null | number | string;
  /** 2301 超限价合计 */
  ybOverlmtAmt?: null | number | string;
  /** 2301 先行自付合计 */
  ybPreselfpayAmt?: null | number | string;
  /** 2301 自付比例（展示用） */
  ybSelfpayProp?: null | number | string;
}

/** 住院结算支付明细分录 */
export interface InpatientSettlePaymentDetailDto {
  amount: number | string;
  payChannelCode: string;
}

/** 确认住院结算：预交金原路退 Win 回传项 */
export interface InpatientSettleClientRefundItemDto {
  clientRefundResult: import('#/api/payment/payment.types').ClientRefundResultDto;
  originalPaymentId: string;
}

/** 确认住院结算请求 */
export interface ConfirmInpatientSettleRequest {
  billDate?: string;
  chargeItemIds: string[];
  clientRefundResults?: InpatientSettleClientRefundItemDto[];
  clientScanResult?: import('#/api/payment/payment.types').ClientScanResultDto;
  encounterId: string;
  patientId: string;
  paymentDetails: InpatientSettlePaymentDetailDto[];
  paymentDraftId: string;
  ybPreSettleId?: string;
  /** 须与预结算一致；未选折扣勿传 */
  cashierDiscountRate?: number;
  /** 须与预结算一致；有折扣时必填 */
  discountPackageBusNo?: string;
  /** 须与预结算一致；金额类时传 */
  cashierDiscountAmount?: number;
  /** 预结算成功后刷新的就诊凭证类型（吉林 FMI 卡密短时效） */
  mdtrtCertType?: string;
  /** 预结算成功后刷新的就诊凭证号/卡密 */
  mdtrtCertNo?: string;
}

/** 确认住院结算响应 */
export interface ConfirmInpatientSettleResponse {
  advanceRefundPaymentId?: string;
  dischargeFullSettle?: boolean;
  insuranceSettled?: boolean;
  invoiceDraftId?: string;
  invoiceStatus?: string;
  paymentId: string;
  /** 预交金扫码原路退是否待第二阶段 */
  prepayRefundPending?: boolean;
  /** 待原路退计划（pending 时有值） */
  prepayRefundPlan?: InpatientPrepayRefundPlanItemDto[];
  successMessageCode?: string;
  ybSetlId?: string;
}

/** 医保出院第二阶段：预交金原路退完结请求 */
export interface CompleteInpatientDischargePrepayRefundRequest {
  clientRefundResults?: InpatientSettleClientRefundItemDto[];
  encounterId: string;
  patientId: string;
}

/** 2304 setldetail 一行，用来把其他支出写成具体基金名 */
export interface SettledInsuranceFundLineDto {
  fundPayamt?: null | number | string;
  fundPayType?: null | string;
  fundPayTypeName?: null | string;
}

/** 已结算/反结历史支付单摘要（IF-IP-STL-07 增量） */
export interface SettledPaymentBriefDto {
  /** 渠道实收合计 C（现金/微信等；不含冲抵与医保基金） */
  channelPayable?: null | number | string;
  /** 预交金冲抵额 O */
  depositOffsetAmount?: null | number | string;
  /**
   * 出院全结同秒现金退预交金合计（后端按 HOSPITAL_DEPOSIT/UN_PAY 与 bill_date 回填）。
   * 已结页「应付个人现金」须据此展示退现金，禁止仅凭 O>0 且 C=0 写「无需收退」。
   */
  prepayRefundAmount?: null | number | string;
  /** 是否全额退清预交金（R6：P=0 且应退>0） */
  prepayFullRefund?: boolean | null;
  /** 是否已关联医保正式结算回执 */
  insuranceSettled?: boolean;
  payMethodText?: string;
  paymentId: string;
  /** 支付业务单号（fin_payment_reconciliation.payment_no） */
  paymentNo?: string;
  /** 个人现金应付 P（与主单 display/tendered 一致） */
  personalCashPayable?: null | number | string;
  /** 展示绝对值，不含反结符号（优先认 P） */
  receivableTotal: number | string;
  /** FORWARD 正向结单 / REVERSE 逆向反结单 */
  recordType?: 'FORWARD' | 'REVERSE' | string;
  /** 逆向单指向的原单 ID */
  relationId?: string;
  /** reverseEnabled=false 时的 Tooltip 文案 */
  reverseDisabledReason?: string;
  /** 是否可在收银台点击反结（未离院） */
  reverseEnabled?: boolean;
  /** 是否可在收银台点击召回（已离院 DISCHARGED） */
  recallEnabled?: boolean;
  /** 带符号展示金额：正向为正、逆向为负（认 P） */
  signedAmount?: number | string;
  settleTime: string;
  /** PaymentStatus code，如 SUCCESS / REFUNDED */
  statusEnum?: string;
  ybAcctPay?: null | number | string;
  ybActPayDedc?: null | number | string;
  ybCvlservPay?: null | number | string;
  ybFulamtOwnpayAmt?: null | number | string;
  ybFundPaySumamt?: null | number | string;
  ybHifpPay?: null | number | string;
  ybInscpScpAmt?: null | number | string;
  ybMedfeeSumamt?: null | number | string;
  ybOthPay?: null | number | string;
  ybOverlmtSelfpay?: null | number | string;
  ybPreselfpayAmt?: null | number | string;
  ybPsnCashPay?: null | number | string;
  /** 结算模式：DISCHARGE_FULL / MID_SETTLE */
  settleMode?: string;
  ybPsnNo?: null | string;
  ybPsnName?: null | string;
  ybInsutype?: null | string;
  ybMedType?: null | string;
  ybPsnType?: null | string;
  ybClrOptins?: null | string;
  ybSetlTime?: null | string;
  ybPoolPropSelfpay?: null | number | string;
  ybHifesPay?: null | number | string;
  ybHifmiPay?: null | number | string;
  ybHifobPay?: null | number | string;
  ybMafPay?: null | number | string;
  ybHifdmPay?: null | number | string;
  ybPsnPartAmt?: null | number | string;
  ybAcctMulaidPay?: null | number | string;
  ybBalc?: null | number | string;
  /** setldetail 基金分项 */
  ybFundDetails?: null | SettledInsuranceFundLineDto[];
}

/** 已结算单查阅请求 */
export interface LoadSettledInpatientPaymentViewRequest {
  encounterId: string;
  patientId: string;
  paymentId?: string;
  presentationMode?: InpatientSettlePresentationMode | string;
}

/** 已结算单查阅响应（含历史 NET） */
export interface LoadSettledInpatientPaymentViewResponse {
  activePaymentId: string;
  categories?: InpatientSettleCategorySummaryDto[];
  encounterId: string;
  lines?: InpatientSettleChargeLineDto[];
  operatorName?: string;
  payMethodText?: string;
  payments: SettledPaymentBriefDto[];
  /** 历史 signedAmount 代数和，一正一负抵净 */
  netSettleTotal?: null | number | string;
  receivableTotal?: null | number | string;
  settleTime?: string;
  /** 医保结算单票面基础信息 */
  idCardNo?: string;
  nationalityCode?: string;
  employerName?: string;
  admissionDiagnosisText?: string;
  dischargeDiagnosisText?: string;
  stayDaysText?: string;
  doctorCode?: string;
  admissionDate?: string;
  dischargeDate?: string;
  visitCountText?: string;
}

/** 住院反结请求（IF-IP-RVS-01） */
export interface ReverseInpatientSettleRequest {
  encounterId: string;
  patientId: string;
  paymentId: string;
}

/** 住院反结响应 */
export interface ReverseInpatientSettleResponse {
  refundPaymentId?: string;
  succeeded?: boolean;
}

/** 住院出院召回请求（IF-IP-RCL-01；已离院） */
export interface RecallInpatientDischargeRequest {
  encounterId: string;
  patientId: string;
  /** 可选；空则后端取末次正向 SUCCESS 出院全结单 */
  paymentId?: string;
}

/** 住院出院召回响应 */
export interface RecallInpatientDischargeResponse {
  encounterId?: string;
  refundPaymentId?: string;
  requiresBedAssignment?: boolean;
  succeeded?: boolean;
  targetStatusEnum?: string;
}
