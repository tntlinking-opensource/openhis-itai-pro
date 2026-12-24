<script setup lang="ts">
import type { TableInstance } from 'element-plus';

import type {
  ChargeDiscountCashierPackageOption,
  ChargeQueueRowDto,
  ChargeSettlementInsuranceSummaryDto,
  ChargeSettlementPaymentLineDto,
  PendingChargeItemRowDto,
  PreSettleChargeLinePreviewDto,
  PreSettleOutpatientChargesResponse,
  PreviewOutpatientChargeDiscountLineDto,
} from '#/api/outpatient-charge/outpatient-charge.types';
import type { BillingPatientCardPatient } from '#/components/charge/billing-patient-card.types';

import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue';

import { RotateCw } from '@zxplat/icons';

import { useDebounceFn } from '@vueuse/core';
import InsutypeCashierTag from '#/chs/components/insutype-cashier-tag.vue';
import { formatInsutypeCashierLabel } from '#/chs/constants/reconciliation';
import {
  runWorkInjuryCharge2207Invoke,
  runWorkInjuryChargePreSettleInvoke,
  runWorkInjuryRefundReverse,
} from '#/chs/work-injury/use-work-injury-settle';
import WorkInjuryFilingDetailDialog from '#/chs/work-injury/work-injury-filing-detail-dialog.vue';
import dayjs from 'dayjs';
import {
  ElButton,
  ElDatePicker,
  ElInputNumber,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElPagination,
  ElRadio,
  ElRadioGroup,
  ElSelect,
  ElTabPane,
  ElTable,
  ElTableColumn,
  ElTabs,
  ElTag,
  ElTooltip,
} from 'element-plus';

import {
  CHARGE_DISCOUNT_SCHEME,
  discountRateToZhe,
  zheToDiscountRate,
} from '#/api/basic/charge-discount-config';
import { createDoctorStationDiagnosisHttpClient } from '#/api/doctor-station/diagnosis-api-client';
import {
  httpCompensateInsuranceSettlementsByPayment,
  httpConfirmOutpatientChargeSettlement,
  httpConfirmOutpatientInsuranceBeforeScan,
  httpLoadChargePageInit,
  httpLoadPendingChargeItems,
  httpPageOutpatientChargeQueue,
  httpPrepareUnionPayMakeupCollect,
  httpPreSettleOutpatientCharges,
  httpPreviewOutpatientChargeDiscounts,
  httpSwitchEncounterChargeItemsToSelfPay,
} from '#/api/outpatient-charge/outpatient-charge.http';
import BillingPatientCard from '#/components/charge/billing-patient-card.vue';
import EinvoiceBillAmountMismatchBanner from '#/components/einvoice/EinvoiceBillAmountMismatchBanner.vue';
import SectionTitle from '#/components/layouts/section-title.vue';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import StationTriPaneLayout from '#/components/layouts/station-tri-pane-layout.vue';
import SelectFuzzyInput from '#/components/select-fuzzy-input.vue';
import { usePrintClientWarmup } from '#/composables/use-print-client-warmup';
import { isScanPayChannel, useUnionPayScanPay } from '#/composables/payment/useUnionPayScanPay';
import { useRequest } from '#/hooks/use-request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { resolveInsuranceOthPayLabel } from '#/chs/composables/build-insurance-reimbursement-detail-rows';
import {
  isChronicMedicalTypeCode,
  resolveOpspFilingPeriod,
} from '#/utils/chronic-medical-type';
import { buildDefaultDateRangeShortcuts } from '#/utils/format/date-picker-shortcuts';
import {
  getDateRangeQuick,
  getLocalDayRangeDateTimeStrings,
} from '#/utils/format/date-range-quick';
import { sumMoneyThenSettle } from '#/utils/format/money-scale';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  alignCashPaymentRowsToReceivable,
  buildCashPaymentDetailsForSubmit,
  type CashPaymentDetailRow,
  hasScanPayInCashPaymentRows,
  resolveExclusiveScanPayRowAmount,
  seedCashPaymentDetailRows,
  validateCashPaymentDetailsAgainstReceivable,
} from '#/utils/payment/multi-payment-details';
import {
  FALLBACK_DEFAULT_PAY_CHANNEL,
  optionDtosToPayChannelOptions,
  resolveCollectPayChannelCode,
} from '#/utils/payment/payment-channel-options';
import {
  cacheClientScanResult,
  clearCachedClientScanResult,
  hasCachedClientScanSuccess,
} from '#/utils/payment/scan-settle-cache';
import {
  ScanSettleIncompleteError,
  ScanSettleRefundedError,
  settleWithScanRecovery,
} from '#/utils/payment/scan-settle-recovery';
import { submitScanPayment } from '#/utils/payment/submit-scan-payment';
import {
  isUncertainUnionPayScanFailure,
  UNION_PAY_SCAN_UNCERTAIN_MESSAGE,
} from '#/utils/payment/union-pay-scan-failure';
import { httpGetBpcOrdersByPayment } from '#/api/payment/union-pay-bpc';
import { printChargeFeeList } from '#/utils/print/print-charge-fee-list';
import { printChargeInvoice } from '#/utils/print/print-charge-invoice';
import { printChargeReceipt, schedulePrintChargeReceipt } from '#/utils/print/print-charge-receipt';

import {
  formatPatientFeeMoney,
  seedPersistedDiscountedAmountOnRow,
  seedPersistedDiscountedAmounts,
  summarizeOutpatientChargeFeeAmounts,
} from '../services/patient-fee-summary.service';
import '../charge-workbench-panel.css';
import {
  CHARGE_ITEM_STATUS_LABEL_TAG,
  OUTPATIENT_CHARGE_DEFAULT_SELECT_ALL_PENDING,
  OUTPATIENT_CHARGE_PAY_CHANNEL_OPTIONS,
  OUTPATIENT_CHARGE_SETTLE_OUTCOME_COMPLETED,
  resolveOutpatientChargeSwitchAccountMessage,
} from './outpatient-charge.constants';
import {
  chooseOutpatientChargeInsuranceMedium,
  outpatientChargeReadCredentialFailHint,
  outpatientChargeReadCredentialHint,
  outpatientChargeReadCredentialLabel,
  resolveInsuranceContractId,
  resolveOutpatientChargeInsuranceContext,
  buildPerDiseaseSettleHint,
  collectInsuranceDiseaseLabels,
  countInsuranceSettleGroups,
  isPendingChargeItemSelfPayFeeNature,
  keepSingleInsuranceDiseaseRows,
  selectionIncludesInsuranceItems,
  selectionIncludesWorkInjuryItems,
  singleSelectedInsuranceGroupKey,
} from './use-outpatient-charge-insurance';
import { isStaleCrossRoleError } from '#/utils/http/stale-cross-role-error';
import { isUnmappedYbNoComplianceError } from '#/utils/http/format-catalog-unmapped-yb-error';
import ChargeProgressDialog, { type ChargeProgressStep } from './charge-progress-dialog.vue';
import ChargePaymentRecordsDialog from './payment-records-dialog.vue';
import ChargeSettlementDialog from './settlement-dialog.vue';
import DetailAuditRemindDialog from '#/chs/components/detail-audit-remind-dialog.vue';
import {
  runOpDetailAuditGate,
  type DetailAuditRemindDialogExpose,
} from '#/chs/composables/use-detail-audit-gate';
import { resolveInsuranceContractById } from '#/chs/utils/resolve-insurance-contract-bus-no';

defineOptions({
  name: 'ChargeOpCharge',
});

/** 主列表展平行：同一收费单（支付单/单据号）合并勾选 */
interface ChargeDetailTableRow extends PendingChargeItemRowDto {
  billGroupKey: string;
  billGroupLineCount: number;
  isFirstLineInBillGroup: boolean;
  paymentId?: string;
  paymentNo?: string;
}

/** 同一收费单内需纵向合并的列 */
usePrintClientWarmup();

const detailAuditDialogRef = ref<DetailAuditRemindDialogExpose | null>(null);

const QUEUE_TAB = {
  ALL: 'ALL',
  PENDING: 'PENDING',
  SETTLED: 'SETTLED',
} as const;

/** 中区 Tab：待收 / 已收（退费走独立退费页，不与收费同页） */
const CENTER_TAB = {
  PENDING: 'PENDING',
  SETTLED: 'SETTLED',
} as const;

const queueTabCode = ref<string>(QUEUE_TAB.PENDING);
const centerTabCode = ref<string>(CENTER_TAB.PENDING);
const keyword = ref('');
/** 默认查当天；请求时再拼本地日 00:00:00～23:59:59 */
const dateRange = ref<[string, string] | null>(getDateRangeQuick({ strategy: 'calendar-day' }));
/** 区间查询：展开面板默认快捷时间范围 */
const dateRangeShortcuts = buildDefaultDateRangeShortcuts();
const queuePager = reactive({
  pageNo: 1,
  pageSize: 20,
});
const queueRecords = ref<ChargeQueueRowDto[]>([]);
const queueTotal = ref(0);
const queueLoading = ref(false);

const selectedEncounterId = ref('');
/** 工伤收费缺类型12审批时，引导一键备案用的 contractId */
const workInjuryFilingContractId = ref<string | number | undefined>(undefined);
const workInjuryFilingDialogRef = ref<InstanceType<typeof WorkInjuryFilingDetailDialog> | null>(
  null,
);
const pendingItems = ref<PendingChargeItemRowDto[]>([]);
/** 是否允许转医保/转自费（须双账户；纯自费挂号为 false） */
const accountSwitchEnabled = ref(false);
/** 本就诊全部成功支付摘要（账单时间倒序；可含挂号费单） */
const settlementInsuranceOptions = ref<ChargeSettlementInsuranceSummaryDto[]>([]);
/** 当前选中的支付流水主键（支付记录弹窗 / 补打回落） */
const selectedSettlementPaymentId = ref('');
/** 支付记录弹窗 */
const paymentRecordsVisible = ref(false);

/**
 * 支付单绑定收费项主键（优先 chargeItemIds，缺省回落 chargeLines）。
 *
 * @param payment 成功支付摘要
 */
function resolvePaymentBoundChargeItemIds(
  payment: ChargeSettlementInsuranceSummaryDto,
): string[] {
  const fromIds = (payment.chargeItemIds ?? [])
    .map((id) => String(id ?? '').trim())
    .filter(Boolean);
  if (fromIds.length > 0) {
    return fromIds;
  }
  return (payment.chargeLines ?? [])
    .map((line) => String(line.chargeItemId ?? '').trim())
    .filter(Boolean);
}

/**
 * 收费页「已收」/支付记录展示用：只保留与 IF-OPC-03 收银明细有交集的支付单。
 * 纯挂号费单不在收银列表（BR-OPC-013），自然滤掉，避免已收卡片露出挂号诊查费。
 */
const cashierSettlementPayments = computed(() => {
  const cashierIds = new Set(
    pendingItems.value.map((row) => String(row.chargeItemId ?? '').trim()).filter(Boolean),
  );
  return settlementInsuranceOptions.value.filter((payment) => {
    const boundIds = resolvePaymentBoundChargeItemIds(payment);
    if (boundIds.length === 0) {
      return false;
    }
    return boundIds.some((id) => cashierIds.has(id));
  });
});
const selectedChargeRows = ref<PendingChargeItemRowDto[]>([]);
/** 主列表勾选的已结算支付单（补打小票） */
const selectedSettledPaymentIds = ref<string[]>([]);
/** 已收单据卡：费用明细展开的支付单主键集合 */
const settledDetailOpenIds = ref<Set<string>>(new Set());

/** 已收 Tab 当前选中的支付单主键 */
const selectedSettledPaymentId = ref('');

const preSettleSnapshot = ref<null | PreSettleOutpatientChargesResponse>(null);
/** 预结算成功时锁定勾选 id，避免弹窗打开后表格勾选变化导致与草稿不一致 */
const lockedChargeItemIds = ref<string[]>([]);
/** 读卡 1101 返回的个账支付前余额，供确认收费弹窗「账户信息」展示 */
const settlementInsuranceBalc = ref<null | number | string>(null);

/** 结算弹窗预览行：从待收明细补齐数量与单位（预结算接口不返回） */
const settlementPreviews = computed<PreSettleChargeLinePreviewDto[]>(() => {
  const previews = preSettleSnapshot.value?.previews ?? [];
  if (previews.length === 0) {
    return previews;
  }
  const lockedIds = new Set(lockedChargeItemIds.value);
  const quantityByChargeItemId = new Map<
    string,
    Pick<PendingChargeItemRowDto, 'quantityDisplay' | 'quantityUnit'>
  >();
  for (const row of pendingItems.value) {
    if (lockedIds.has(row.chargeItemId)) {
      quantityByChargeItemId.set(row.chargeItemId, {
        quantityDisplay: row.quantityDisplay,
        quantityUnit: row.quantityUnit,
      });
    }
  }
  return previews.map((preview) => {
    const quantity = quantityByChargeItemId.get(preview.chargeItemId);
    if (!quantity) {
      return preview;
    }
    return {
      ...preview,
      quantityDisplay: quantity.quantityDisplay,
      quantityUnit: quantity.quantityUnit,
    };
  });
});
/** 确认收费/报销详情共用：把医疗类别与病种挂进源，禁止 oth_pay 显示成「其他支出」 */
const settlementReimbursementSource = computed((): null | Record<string, unknown> => {
  const snap = preSettleSnapshot.value;
  if (!snap?.insurancePreSettled) {
    return null;
  }
  const group = (snap.insuranceGroups ?? []).find((row) => row != null) ?? null;
  const chronicItem = pendingItems.value.find((row) =>
    isChronicMedicalTypeCode(row.medTypeCode),
  );
  return {
    ...(snap as unknown as Record<string, unknown>),
    medType: group?.medType ?? chronicItem?.medTypeCode ?? '',
    medTypeDisplay: group?.medTypeDisplay ?? chronicItem?.medTypeDisplay ?? '',
    diseName: group?.diseName ?? chronicItem?.diseName ?? '',
  };
});

const settlementInsuranceBreakdown = computed(() => {
  const snap = preSettleSnapshot.value;
  if (!snap?.insurancePreSettled) {
    return [];
  }
  const isCvlserv = String(snap.ybCvlservFlag ?? '').trim() === '1';
  // 基金合计 ≠ 统筹：统筹用 hifp；oth 按医疗类别具名（慢病禁止「其他支出」）
  const acctPay = Number(snap.ybAcctPay ?? 0);
  const mulaidPay = Number(snap.ybAcctMulaidPay ?? 0);
  const wltPay = Number(snap.ybWltPay ?? 0);
  const wltAcctMulaidPay = Number(snap.ybWltAcctMulaidPay ?? 0);
  // 有共济时个账文案标明「含家庭共济」，避免与本人个账余额对照时误判；个账≠现金自付
  const accountPayLabel =
    Number.isFinite(mulaidPay) && mulaidPay > 0.001
      ? '医保个账（含家庭共济）'
      : '医保个账';
  const othLabel = resolveInsuranceOthPayLabel(settlementReimbursementSource.value);
  // 基金细项按国家局 setlinfo 拆开展示（基本/大病/救助等），禁止收成一个病种名
  const rows: Array<{ key: string; label: string; value: number }> = [
    { key: 'fundPay', label: '基金支付合计', value: Number(snap.ybFundPaySumamt ?? 0) },
    { key: 'poolingPay', label: '基本医保统筹', value: Number(snap.ybHifpPay ?? 0) },
  ];
  const pushFundIf = (key: string, label: string, raw: null | number | string | undefined) => {
    const n = Number(raw ?? 0);
    if (!Number.isFinite(n) || Math.abs(n) < 0.000_001) {
      return;
    }
    rows.push({ key, label, value: n });
  };
  // 公务员：有标志则始终占一行（可含 0）；无标志时有金额才展示
  if (isCvlserv) {
    rows.push({
      key: 'cvlservPay',
      label: '公务员医疗补助',
      value: Number(snap.ybCvlservPay ?? 0),
    });
  } else {
    pushFundIf('cvlservPay', '公务员医疗补助', snap.ybCvlservPay);
  }
  pushFundIf('hifesPay', '企业补充医保', snap.ybHifesPay);
  pushFundIf('hifmiPay', '居民大病保险', snap.ybHifmiPay);
  pushFundIf('hifobPay', '职工大额补助', snap.ybHifobPay);
  pushFundIf('mafPay', '医疗救助基金', snap.ybMafPay);
  pushFundIf('hifdmPay', '伤残人员医疗保障', snap.ybHifdmPay);
  pushFundIf('otherPay', othLabel, snap.ybOthPay);
  rows.push(
    { key: 'accountPay', label: accountPayLabel, value: acctPay },
    { key: 'mulaidPay', label: '家庭共济', value: mulaidPay },
  );
  // 内蒙古 V1.29/V1.34：有值才展示钱包/跨省共济分项
  if (Number.isFinite(wltPay) && wltPay > 0.001) {
    rows.push({ key: 'wltPay', label: '医保钱包', value: wltPay });
  }
  if (Number.isFinite(wltAcctMulaidPay) && wltAcctMulaidPay > 0.001) {
    rows.push({ key: 'wltAcctMulaidPay', label: '跨省共济', value: wltAcctMulaidPay });
  }
  rows.push(
    { key: 'deductibleLine', label: '起付线', value: Number(snap.ybActPayDedc ?? 0) },
    { key: 'cashPay', label: '个人现金', value: Number(snap.ybPsnCashPay ?? 0) },
    { key: 'finalReceivable', label: '个人现金（待收）', value: Number(snap.displayAmount ?? 0) },
  );
  return rows;
});

/** 预结算透传的公务员标志（仅 cvlserv_flag=1 才回显） */
const settlementCvlservFlag = computed(() => {
  const flag = preSettleSnapshot.value?.ybCvlservFlag;
  if (flag === undefined || flag === null) {
    return undefined;
  }
  const text = String(flag).trim();
  if (text !== '1') {
    return undefined;
  }
  return text;
});
const settlementSummaryInsurance = computed(() =>
  Number(preSettleSnapshot.value?.ybMedfeeSumamt ?? 0),
);
const settlementSummarySelfPay = computed(() =>
  Number(preSettleSnapshot.value?.selfPayRollup?.totalAmount ?? 0),
);
const settlementInsuranceGroups = computed(() => preSettleSnapshot.value?.insuranceGroups ?? []);
/** 待收里有多个慢特病时，列表上方写明每个病种要单独结一笔 */
const multiDiseaseSettleHint = computed(() =>
  buildPerDiseaseSettleHint(
    collectInsuranceDiseaseLabels(
      pendingItems.value.filter((row) => isPendingChargeItemSelectable(row)),
    ),
  ),
);
const settlementVisible = ref(false);
const preSettleLoading = ref(false);
/** 银联补收：复用已确认 2207，禁止扫码失败/落账失败时误冲正医保 */
const unionPayMakeupCollectMode = ref(false);
const makeupCollectLoading = ref(false);

/** 已配置 ACTIVE 打折内容时展示折扣控件；未配置则隐藏 */
const discountFeatureEnabled = ref(false);
/** 收银台可选折扣套餐（来自 loadChargePageInit） */
const discountPackages = ref<ChargeDiscountCashierPackageOption[]>([]);
/** 已选套餐编号；null/空=不打折（禁止默认选中任一套餐） */
const selectedDiscountBusNo = ref<null | string>(null);
/** 款员折扣录入（折）；空=不传 cashierDiscountRate */
const cashierDiscountZhe = ref<null | number>(null);
/** 款员优惠额（元）；金额类套餐 */
const cashierDiscountAmountYuan = ref<null | number>(null);
/**
 * 最近一次列表试算的金额/抹零优惠合计（元）。
 * 金额路径行折后价保持原价，折后合计/待收须减此值（BR-OPC-029/033）。
 */
const listPreviewAmountModeGap = ref(0);

const selectedDiscountPackage = computed(() => {
  const busNo = (selectedDiscountBusNo.value ?? '').trim();
  if (!busNo) {
    return null;
  }
  return discountPackages.value.find((p) => p.busNo?.trim() === busNo) ?? null;
});

/** 固定折扣：折率只读带出；自由折扣：可手填 */
const discountZheReadonly = computed(() => {
  const scheme = selectedDiscountPackage.value?.schemeEnum?.trim();
  return scheme === CHARGE_DISCOUNT_SCHEME.FIXED_RATE;
});

const showCashierDiscountZhe = computed(() => {
  const scheme = selectedDiscountPackage.value?.schemeEnum?.trim();
  return (
    scheme === CHARGE_DISCOUNT_SCHEME.FIXED_RATE ||
    scheme === CHARGE_DISCOUNT_SCHEME.FREE_RATE
  );
});

const discountAmountReadonly = computed(() => {
  const scheme = selectedDiscountPackage.value?.schemeEnum?.trim();
  return scheme === CHARGE_DISCOUNT_SCHEME.FIXED_AMOUNT;
});

const showCashierDiscountAmount = computed(() => {
  const scheme = selectedDiscountPackage.value?.schemeEnum?.trim();
  return (
    scheme === CHARGE_DISCOUNT_SCHEME.FIXED_AMOUNT ||
    scheme === CHARGE_DISCOUNT_SCHEME.FREE_AMOUNT
  );
});

/**
 * 折扣控件是否可操作：勾选行全部为自费费用性质才放开。
 * 医保/公费/工伤项目常显但禁用（按项目费用性质，不是按人）。
 */
const discountControlsEnabled = computed(() => {
  if (!discountFeatureEnabled.value || !selectedEncounterId.value) {
    return false;
  }
  const rows = selectedChargeRows.value.filter((row) => !isOutpatientChargeItemSettled(row));
  if (rows.length === 0) {
    return false;
  }
  return rows.every((row) => isPendingChargeItemSelfPayFeeNature(row));
});

/** 已选套餐但自由折/额未填齐 */
const discountSelectionIncomplete = computed(() => {
  if (!String(selectedDiscountBusNo.value ?? '').trim()) {
    return false;
  }
  if (showCashierDiscountZhe.value && !discountZheReadonly.value) {
    return cashierDiscountZhe.value === null || cashierDiscountZhe.value === undefined;
  }
  if (showCashierDiscountAmount.value && !discountAmountReadonly.value) {
    return (
      cashierDiscountAmountYuan.value === null ||
      cashierDiscountAmountYuan.value === undefined
    );
  }
  return false;
});

/** 最近一次预结算实际提交的折扣，正式结算须原样带回 */
const lockedCashierDiscountRate = ref<null | number>(null);
const lockedDiscountPackageBusNo = ref<null | string>(null);
const lockedCashierDiscountAmount = ref<null | number>(null);

/** 确认收费过程进度（读卡 / 预结算 / 正式结算） */
const chargeProgressVisible = ref(false);
const chargeProgressTitle = ref('收费处理中');
const chargeProgressSteps = ref<ChargeProgressStep[]>([]);
const chargeProgressActiveIndex = ref(0);
const chargeProgressDetail = ref('');

function openChargeProgress(title: string, steps: ChargeProgressStep[], detail = '') {
  chargeProgressTitle.value = title;
  chargeProgressSteps.value = steps;
  chargeProgressActiveIndex.value = 0;
  chargeProgressDetail.value = detail;
  chargeProgressVisible.value = true;
}

function setChargeProgressStep(index: number, detail?: string) {
  chargeProgressActiveIndex.value = index;
  if (detail !== undefined) {
    chargeProgressDetail.value = detail;
  }
}

function closeChargeProgress() {
  chargeProgressVisible.value = false;
  chargeProgressDetail.value = '';
}
const confirmSettleLoading = ref(false);
/** 本窗口已因扫码失败冲正医保：禁止再扫，必须关闭后重新预结算 */
const insuranceReversedLock = ref(false);
/** 补打收费小票 loading */
const reprintLoading = ref(false);
/** 打印针式发票 loading */
const invoicePrintLoading = ref(false);
/** 打印门诊患者费用清单 loading */
const feeListPrintLoading = ref(false);

/** 组合收款明细行（结算弹窗编辑；合计须等于个人现金应收） */
const paymentDetailRows = ref<CashPaymentDetailRow[]>(
  seedCashPaymentDetailRows(0, FALLBACK_DEFAULT_PAY_CHANNEL),
);

const payChannelOptions = ref([...OUTPATIENT_CHARGE_PAY_CHANNEL_OPTIONS]);
const scanCode = ref('');
const scanStatusText = ref('');

const {
  scanPayEnabled,
  hasScanPayChannel,
  effectivePayChannelOptions,
  refreshUnionPayCapabilities,
} = useUnionPayScanPay(() => payChannelOptions.value);

/** 预结算后患者现金应付（个账/基金全额时为 0） */
const settlementCashPay = computed(() => {
  const cash = Number(preSettleSnapshot.value?.displayAmount ?? 0);
  return Number.isFinite(cash) ? cash : 0;
});

/** 零现金时禁止选扫码，避免误提交 SCAN_PAY 导致 2207 后本地回滚 */
const settlementPayChannelOptions = computed(() => {
  if (settlementCashPay.value > 0.001) {
    return effectivePayChannelOptions.value;
  }
  return effectivePayChannelOptions.value.filter((opt) => !isScanPayChannel(opt.value));
});

const settlementScanPayEnabled = computed(
  () => hasScanPayChannel.value && settlementCashPay.value > 0.001,
);

/** 半成功：本机已有银联成功凭证时锁定付款码，禁止重扫 */
const settlementScanInputLocked = computed(() => {
  const draftId = preSettleSnapshot.value?.paymentDraftId;
  if (draftId == null || draftId === '') {
    return false;
  }
  return hasCachedClientScanSuccess(draftId);
});

/** 待收 L2 ElTable */
const pendingTableRef = ref<null | TableInstance>(null);
/** 程序同步勾选时跳过 selection-change */
const syncingChargeSelection = ref(false);

/** 是否已结算行（仅认 statusCode） */
function isOutpatientChargeItemSettled(row: PendingChargeItemRowDto) {
  return (
    String(row.statusCode ?? '')
      .trim()
      .toUpperCase() === 'SETTLED'
  );
}

/** 仅非「已结算」行可勾选 */
function isPendingChargeItemSelectable(row: PendingChargeItemRowDto) {
  return !isOutpatientChargeItemSettled(row);
}

/** 正式结算失败：Stale 跨角色（如签退后旧 draft） */
function isOutpatientChargeStaleSettlementError(error: unknown) {
  return isStaleCrossRoleError(error);
}

/**
 * 预结算/工伤 Win 错误文案。
 * <p>{@code RequestClient} 失败时 throw 的是 {@code response.data}（普通对象，非 Error），
 * 只读 {@code instanceof Error} 会落到无意义兜底并盖住拦截器已提示的真实原因。</p>
 * @returns 需本地再弹的文案；空串表示拦截器已处理、勿再弹
 */
function resolveOutpatientPreSettleErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof Error) {
    return error.message.trim() || fallback;
  }
  if (error && typeof error === 'object') {
    const row = error as {
      message?: unknown;
      msg?: unknown;
      error?: unknown;
      errorCode?: unknown;
      data?: { message?: unknown; msg?: unknown };
      response?: { data?: { message?: unknown; msg?: unknown; error?: unknown } };
    };
    const candidates = [
      row.response?.data?.message,
      row.response?.data?.msg,
      row.response?.data?.error,
      row.message,
      row.msg,
      row.error,
      row.data?.message,
      row.data?.msg,
    ];
    let extracted = '';
    for (const candidate of candidates) {
      if (typeof candidate === 'string' && candidate.trim()) {
        extracted = candidate.trim();
        break;
      }
    }
    const errorCode = typeof row.errorCode === 'string' ? row.errorCode : '';
    // request.ts 对工伤 MODULE_NOT_AVAILABLE / NOT_FOUND 故意不弹，需本地补弹
    if (errorCode === 'MODULE_NOT_AVAILABLE' || errorCode === 'NOT_FOUND') {
      return extracted || fallback;
    }
    // 其余业务 Result：拦截器已 ElMessage，返回空避免二次兜底覆盖
    if (errorCode || row.message != null || row.msg != null) {
      return '';
    }
    return extracted || fallback;
  }
  if (typeof error === 'string' && error.trim()) {
    return error.trim();
  }
  return fallback;
}

/** 抽出预结算错误原文（含拦截器已提示的业务 message），供判断是否引导一键备案。 */
function extractOutpatientPreSettleRawMessage(error: unknown): string {
  if (error instanceof Error) {
    return error.message.trim();
  }
  if (error && typeof error === 'object') {
    const row = error as {
      message?: unknown;
      msg?: unknown;
      error?: unknown;
      data?: { message?: unknown; msg?: unknown };
      response?: { data?: { message?: unknown; msg?: unknown; error?: unknown } };
    };
    const candidates = [
      row.response?.data?.message,
      row.response?.data?.msg,
      row.response?.data?.error,
      row.message,
      row.msg,
      row.error,
      row.data?.message,
      row.data?.msg,
    ];
    for (const candidate of candidates) {
      if (typeof candidate === 'string' && candidate.trim()) {
        return candidate.trim();
      }
    }
  }
  if (typeof error === 'string' && error.trim()) {
    return error.trim();
  }
  return '';
}

function shouldGuideWorkInjuryFiling(message: string): boolean {
  return /类型\s*12|一键备案|审批类型\s*10|联网结算未开通|就医类型|缺少有效门诊工伤审批/.test(
    message,
  );
}

async function resetSettlementAfterAdviceChanged() {
  settlementVisible.value = false;
  scanCode.value = '';
  scanStatusText.value = '';
  preSettleSnapshot.value = null;
  settlementInsuranceBalc.value = null;
  lockedChargeItemIds.value = [];
  lockedCashierDiscountRate.value = null;
  lockedDiscountPackageBusNo.value = null;
  lockedCashierDiscountAmount.value = null;
  await loadPendingForSelectedEncounter();
}

/** 解析当前折扣请求字段；未选套餐=不打折；非法抛错 */
function resolveCashierDiscountRequestFields(): {
  cashierDiscountRate?: number;
  discountPackageBusNo?: string;
  cashierDiscountAmount?: number;
} {
  if (!discountFeatureEnabled.value) {
    return {};
  }
  // 勾选含非自费费用性质时强制不打折
  if (!discountControlsEnabled.value) {
    return {};
  }
  const busNo = (selectedDiscountBusNo.value ?? '').trim();
  if (!busNo) {
    return {};
  }
  const pkg = selectedDiscountPackage.value;
  const scheme = pkg?.schemeEnum?.trim();
  if (
    scheme === CHARGE_DISCOUNT_SCHEME.FIXED_RATE ||
    scheme === CHARGE_DISCOUNT_SCHEME.FREE_RATE
  ) {
    if (
      cashierDiscountZhe.value === null ||
      cashierDiscountZhe.value === undefined
    ) {
      // 自由折扣未填折：等同不打折
      if (scheme === CHARGE_DISCOUNT_SCHEME.FREE_RATE) {
        return {};
      }
    }
    const rate = zheToDiscountRate(cashierDiscountZhe.value);
    if (rate === null) {
      throw new Error('折扣值须在 (0,10] 折内，例如 8.5');
    }
    return { discountPackageBusNo: busNo, cashierDiscountRate: rate };
  }
  if (
    scheme === CHARGE_DISCOUNT_SCHEME.FIXED_AMOUNT ||
    scheme === CHARGE_DISCOUNT_SCHEME.FREE_AMOUNT
  ) {
    const amount = cashierDiscountAmountYuan.value;
    if (amount === null || amount === undefined) {
      if (scheme === CHARGE_DISCOUNT_SCHEME.FREE_AMOUNT) {
        return {};
      }
      throw new Error('请填写优惠金额');
    }
    if (!(amount > 0)) {
      throw new Error('优惠金额须大于 0');
    }
    return {
      discountPackageBusNo: busNo,
      cashierDiscountAmount: Number(amount.toFixed(2)),
    };
  }
  return {};
}

/** 清空折扣套餐与手填（恢复不打折） */
function clearDiscountSelection() {
  selectedDiscountBusNo.value = null;
  cashierDiscountZhe.value = null;
  cashierDiscountAmountYuan.value = null;
  listPreviewAmountModeGap.value = 0;
}

/** 清除优惠（右侧常显区） */
function handleClearDiscountInline() {
  if (!discountControlsEnabled.value && !selectedDiscountBusNo.value) {
    return;
  }
  clearDiscountSelection();
  debouncedDiscountPreview();
}

/** 套餐切换：固定折/额带出配置；自由类清空待手填；清空则不打折 */
function handleDiscountPackageChange(busNo: string | null | undefined) {
  if (!discountControlsEnabled.value) {
    clearDiscountSelection();
    debouncedDiscountPreview();
    return;
  }
  const next = busNo?.trim() || '';
  // 未选/清空：必须回到空，禁止残留套餐编号
  if (!next) {
    clearDiscountSelection();
    debouncedDiscountPreview();
    return;
  }
  selectedDiscountBusNo.value = next;
  const pkg = selectedDiscountPackage.value;
  cashierDiscountZhe.value = null;
  cashierDiscountAmountYuan.value = null;
  if (!pkg) {
    clearDiscountSelection();
    debouncedDiscountPreview();
    return;
  }
  if (pkg.schemeEnum === CHARGE_DISCOUNT_SCHEME.FIXED_RATE) {
    cashierDiscountZhe.value = discountRateToZhe(pkg.discountRate);
  } else if (pkg.schemeEnum === CHARGE_DISCOUNT_SCHEME.FIXED_AMOUNT) {
    const amt = Number(pkg.discountAmount);
    cashierDiscountAmountYuan.value = Number.isFinite(amt) ? amt : null;
  }
  debouncedDiscountPreview();
}

/** 款员手填折率后试算 */
function handleCashierDiscountZheChange() {
  debouncedDiscountPreview();
}

/** 款员手填优惠额后试算 */
function handleCashierDiscountAmountChange() {
  debouncedDiscountPreview();
}

/** 忽略过期折后价试算回包的序号 */
let discountPreviewSeq = 0;

/**
 * 对待收行按当前折扣请求后端折后价并回填列表。
 *
 * 已结算行不参与试算，列上回落金额；折扣录入非法时跳过请求。
 */
async function refreshPendingDiscountedAmounts() {
  const eid = selectedEncounterId.value;
  if (!eid || !discountFeatureEnabled.value) {
    listPreviewAmountModeGap.value = 0;
    return;
  }
  const allPendingIds: string[] = [];
  for (const row of pendingItems.value) {
    // 只试算待收行；已结算金额已是落账结果
    if (isOutpatientChargeItemSettled(row)) {
      continue;
    }
    const id = preserveApiIdForRequest(row.chargeItemId);
    if (id) {
      allPendingIds.push(id);
    }
  }
  if (allPendingIds.length === 0) {
    listPreviewAmountModeGap.value = 0;
    return;
  }
  let discountFields: ReturnType<typeof resolveCashierDiscountRequestFields>;
  try {
    discountFields = resolveCashierDiscountRequestFields();
  } catch (error) {
    const message = error instanceof Error ? error.message : '折扣值不合法';
    ElMessage.warning(message);
    listPreviewAmountModeGap.value = 0;
    return;
  }
  const amountMode = discountFields.cashierDiscountAmount !== undefined;
  // 金额/抹零：按当前勾选行试算，折后合计与确认收费口径一致；折率仍刷全表行价
  const selectedPendingIds: string[] = [];
  if (amountMode) {
    for (const row of selectedChargeRows.value) {
      if (isOutpatientChargeItemSettled(row)) {
        continue;
      }
      const id = preserveApiIdForRequest(row.chargeItemId);
      if (id) {
        selectedPendingIds.push(id);
      }
    }
  }
  const plannedIds =
    amountMode && selectedPendingIds.length > 0 ? selectedPendingIds : allPendingIds;
  const seq = ++discountPreviewSeq;
  try {
    const res = await httpPreviewOutpatientChargeDiscounts({
      encounterId: eid,
      chargeItemIds: plannedIds,
      ...discountFields,
    });
    if (seq !== discountPreviewSeq) {
      return;
    }
    const payload = unwrapDiscountPreviewResponse(res);
    applyDiscountPreviewLines(payload.lines, plannedIds);
    // 金额路径优惠在整单 gap，不在行折后价；须单独记住供折后合计/待收
    if (amountMode) {
      const gapRaw = Number(payload.discountAmountTotal ?? 0);
      listPreviewAmountModeGap.value = Number.isFinite(gapRaw) && gapRaw > 0 ? gapRaw : 0;
    } else {
      listPreviewAmountModeGap.value = 0;
    }
    const anyDiscounted = (payload.lines ?? []).some((line) => line.discounted === true);
    const discountActive =
      discountFields.cashierDiscountRate !== undefined ||
      discountFields.cashierDiscountAmount !== undefined;
    // 款员已选折率但无一命中：折后等于原价
    if (
      discountActive &&
      !anyDiscounted &&
      discountFields.cashierDiscountAmount === undefined
    ) {
      ElMessage.warning('当前待收项目未命中可打折配置，折后价与原价相同');
    }
  } catch (error) {
    listPreviewAmountModeGap.value = 0;
    const message = error instanceof Error ? error.message : '折后价试算失败';
    ElMessage.warning(message);
  }
}

/**
 * 兼容拦截器已解包 / 仍包在 data 里的试算回包。
 *
 * @param res 接口返回
 */
function unwrapDiscountPreviewResponse(
  res: PreviewOutpatientChargeDiscountsResponse | { data?: PreviewOutpatientChargeDiscountsResponse },
): PreviewOutpatientChargeDiscountsResponse {
  if (res && Array.isArray((res as PreviewOutpatientChargeDiscountsResponse).lines)) {
    return res as PreviewOutpatientChargeDiscountsResponse;
  }
  const nested = (res as { data?: PreviewOutpatientChargeDiscountsResponse }).data;
  if (nested && Array.isArray(nested.lines)) {
    return nested;
  }
  return { lines: [] };
}

/**
 * 把试算折后价写回待收列表，并同步已勾选行，保证折后合计跟着变。
 *
 * @param lines 后端返回的折后价行
 * @param plannedIds 本次请求的待收主键顺序；主键对不上时按该顺序回填
 */
function applyDiscountPreviewLines(
  lines: PreviewOutpatientChargeDiscountLineDto[] | undefined,
  plannedIds: string[],
) {
  const safeLines = lines ?? [];
  const amountById = new Map<string, number | string>();
  for (const line of safeLines) {
    const id = preserveApiIdForRequest(line.chargeItemId);
    if (!id || line.discountedAmount === null || line.discountedAmount === undefined) {
      continue;
    }
    amountById.set(id, line.discountedAmount);
  }
  const amountByPlannedIndex = new Map<number, number | string>();
  safeLines.forEach((line, index) => {
    if (line.discountedAmount === null || line.discountedAmount === undefined) {
      return;
    }
    amountByPlannedIndex.set(index, line.discountedAmount);
  });
  const plannedIndexById = new Map<string, number>();
  plannedIds.forEach((id, index) => {
    plannedIndexById.set(id, index);
  });
  // 折后价回填会替换行对象；先锁勾选，避免 ElTable 丢选后右侧结算区整块消失
  const selectedIds = selectedChargeRows.value
    .map((row) => String(row.chargeItemId ?? '').trim())
    .filter(Boolean);
  syncingChargeSelection.value = true;
  pendingItems.value = pendingItems.value.map((row) => {
    if (isOutpatientChargeItemSettled(row)) {
      // 已结算不覆盖落库折后应收
      return seedPersistedDiscountedAmountOnRow(row);
    }
    const id = preserveApiIdForRequest(row.chargeItemId);
    let discountedAmount = id ? amountById.get(id) : undefined;
    if (discountedAmount === undefined && id) {
      const plannedIndex = plannedIndexById.get(id);
      if (plannedIndex !== undefined) {
        discountedAmount = amountByPlannedIndex.get(plannedIndex);
      }
    }
    if (discountedAmount === undefined) {
      return { ...row };
    }
    return { ...row, discountedAmount };
  });
  const amountOnPending = new Map<string, number | string | undefined>();
  for (const row of pendingItems.value) {
    const id = preserveApiIdForRequest(row.chargeItemId);
    if (id) {
      amountOnPending.set(id, row.discountedAmount);
    }
  }
  // 勾选行跟 pending 最新对象对齐，保留费用性质等字段
  const pendingById = new Map(
    pendingItems.value
      .map((row) => [String(row.chargeItemId ?? '').trim(), row] as const)
      .filter(([id]) => Boolean(id)),
  );
  selectedChargeRows.value = selectedIds
    .map((id) => {
      const fresh = pendingById.get(id);
      if (!fresh) {
        return null;
      }
      const discountedAmount = amountOnPending.get(id);
      if (discountedAmount === undefined) {
        return fresh;
      }
      return { ...fresh, discountedAmount };
    })
    .filter((row): row is PendingChargeItemRowDto => row !== null);
  void nextTick(() => {
    applyPendingElTableSelection(selectedChargeRows.value);
    void nextTick(() => {
      syncingChargeSelection.value = false;
    });
  });
}

/** 折扣下拉变更后短延迟再试算，避免连续点选打多次接口 */
const debouncedDiscountPreview = useDebounceFn(() => {
  void refreshPendingDiscountedAmounts();
}, 300);

/** 同步待收勾选到已选行与补打支付单集合 */
function applyPendingTabSelection(rows: PendingChargeItemRowDto[]) {
  selectedChargeRows.value = rows;
  selectedSettledPaymentIds.value = [];
}

/** 将勾选状态同步到 L2 ElTable */
function applyPendingElTableSelection(rows: PendingChargeItemRowDto[]) {
  const table = pendingTableRef.value;
  if (!table) {
    return;
  }
  const selectedIds = new Set(rows.map((row) => String(row.chargeItemId ?? '').trim()));
  table.clearSelection();
  for (const row of pendingTabTableRows.value) {
    const id = String(row.chargeItemId ?? '').trim();
    if (id && selectedIds.has(id)) {
      table.toggleRowSelection(row, true);
    }
  }
}

/**
 * 选中患者并加载明细后：默认勾选待收。多个慢特病时只勾选列表中的第一个病种。
 * 表格 key 随就诊切换会重挂，多等一拍再同步勾选，避免空选。
 */
async function selectAllPendingRowsInGrid(items: PendingChargeItemRowDto[]) {
  if (!OUTPATIENT_CHARGE_DEFAULT_SELECT_ALL_PENDING) {
    return;
  }
  const selectable = items.filter((row) => isPendingChargeItemSelectable(row));
  const kept = keepSingleInsuranceDiseaseRows(selectable, '');
  const diseaseHint = buildPerDiseaseSettleHint(collectInsuranceDiseaseLabels(selectable));
  // 多个慢特病不能一次全选：只留下列表中的第一个病种，普通门诊多诊断可全选
  if (diseaseHint) {
    ElMessage.warning(diseaseHint);
  }
  syncingChargeSelection.value = true;
  try {
    applyPendingTabSelection(kept);
    await nextTick();
    applyPendingElTableSelection(kept);
    await nextTick();
    applyPendingElTableSelection(kept);
  } finally {
    syncingChargeSelection.value = false;
  }
}

/** 将金额安全格式化为两位小数字符串 */
const formatMoney = formatPatientFeeMoney;

/** 表格文本列：空串/空白统一「--」（列表规范 §12.4） */
function dashText(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '--';
  }
  const s = String(value).trim();
  return s.length > 0 ? s : '--';
}

/** 数量列：展示值后拼接单位，如「1支」 */
function formatQuantityDisplay(row: PendingChargeItemRowDto): string {
  const display = dashText(row.quantityDisplay);
  if (display === '--') {
    return '--';
  }
  const unit = String(row.quantityUnit ?? '').trim();
  return unit ? `${display}${unit}` : display;
}

/** 就诊类型列：优先 medTypeDisplay，缺省回落 medTypeCode */
function formatMedTypeDisplay(row: PendingChargeItemRowDto): string {
  const display = dashText(row.medTypeDisplay);
  if (display !== '--') {
    return display;
  }
  return dashText(row.medTypeCode);
}

/**
 * 收费项 → 成功支付摘要：paymentId / paymentNo / billDate。
 * 同一明细若出现在多笔支付中，保留 options 中先遇到的一笔（摘要按账单时间倒序）。
 */
const paymentMetaByItemId = computed(() => {
  const map = new Map<string, { billDate: string; paymentId: string; paymentNo: string }>();
  for (const payment of settlementInsuranceOptions.value) {
    const paymentId = String(payment.paymentId ?? '').trim();
    if (!paymentId) {
      continue;
    }
    const paymentNo = String(payment.paymentNo ?? '').trim() || paymentId;
    const billDate = String(payment.billDate ?? '').trim();
    const meta = { paymentId, paymentNo, billDate };
    // 优先 chargeItemIds；缺省时从 chargeLines 回落
    const ids = payment.chargeItemIds ?? [];
    if (ids.length > 0) {
      for (const rawId of ids) {
        const id = String(rawId ?? '').trim();
        if (id && !map.has(id)) {
          map.set(id, meta);
        }
      }
      continue;
    }
    for (const line of payment.chargeLines ?? []) {
      const id = String(line.chargeItemId ?? '').trim();
      if (id && !map.has(id)) {
        map.set(id, meta);
      }
    }
  }
  return map;
});

/**
 * 将收银台明细按收费单分组：已结算按 paymentId，待收按单据号；同组相邻并打合并标记。
 */
function buildChargeDetailTableRows(items: PendingChargeItemRowDto[]): ChargeDetailTableRow[] {
  const metaByItemId = paymentMetaByItemId.value;
  // 摘要未回填明细时，用当前选中/队列支付流水兜底，保证已结算行仍可整单勾选补打
  const fallbackPaymentId =
    String(selectedSettlementPaymentId.value ?? '').trim() ||
    String(currentQueueRow.value?.paymentId ?? '').trim();
  const decorated = items.map((item, originalIndex) => {
    const chargeItemId = String(item.chargeItemId ?? '').trim();
    const meta = chargeItemId ? metaByItemId.get(chargeItemId) : undefined;
    let paymentId = meta?.paymentId ?? '';
    let paymentNo = meta?.paymentNo ?? '';
    if (!paymentId && isOutpatientChargeItemSettled(item) && fallbackPaymentId) {
      paymentId = fallbackPaymentId;
      paymentNo = fallbackPaymentId;
    }
    const busNo = String(item.busNo ?? '').trim();
    // 已关联支付单用支付主键分组；待收按单据号整单勾选
    const billGroupKey = paymentId
      ? `pay:${paymentId}`
      : `bus:${busNo || chargeItemId || String(originalIndex)}`;
    return {
      item,
      originalIndex,
      billGroupKey,
      paymentId,
      paymentNo,
      settled: isOutpatientChargeItemSettled(item),
    };
  });
  decorated.sort((a, b) => {
    // 待收整单置顶，便于收费；已结算按支付单聚拢，便于补打勾选
    if (a.settled !== b.settled) {
      return a.settled ? 1 : -1;
    }
    const keyCompare = a.billGroupKey.localeCompare(b.billGroupKey);
    if (keyCompare !== 0) {
      return keyCompare;
    }
    return a.originalIndex - b.originalIndex;
  });
  const groupCounts = new Map<string, number>();
  for (const row of decorated) {
    groupCounts.set(row.billGroupKey, (groupCounts.get(row.billGroupKey) ?? 0) + 1);
  }
  const seenGroups = new Set<string>();
  return decorated.map((row) => {
    const isFirstLineInBillGroup = !seenGroups.has(row.billGroupKey);
    if (isFirstLineInBillGroup) {
      seenGroups.add(row.billGroupKey);
    }
    return {
      ...row.item,
      paymentId: row.paymentId || undefined,
      paymentNo: row.paymentNo || undefined,
      billGroupKey: row.billGroupKey,
      isFirstLineInBillGroup,
      billGroupLineCount: groupCounts.get(row.billGroupKey) ?? 1,
    };
  });
}

/** 当前选中队列行 */
const currentQueueRow = computed(
  () => queueRecords.value.find((r) => r.encounterId === selectedEncounterId.value) ?? null,
);

/** 性别：优先 `genderEnumText`，否则 `genderCode`（与医生站读模型一致） */
function chargeQueueGenderDisplay(row: ChargeQueueRowDto | null | undefined): string {
  if (!row) return '—';
  const text = (row.genderEnumText ?? '').trim();
  if (text) return text;
  const code = (row.genderCode ?? '').trim();
  return code || '—';
}

/** 已选明细原价合计（展示用，以预结算返回为准收费） */
const selectedChargeSum = computed(() =>
  sumMoneyThenSettle(selectedChargeRows.value.map((row) => row.totalPrice ?? 0)),
);

/** 已选明细折后合计：折率用行折后价；金额/抹零再减整单优惠合计 */
const selectedDiscountedSum = computed(() => {
  const lineSum = sumMoneyThenSettle(
    selectedChargeRows.value.map((row) => row.discountedAmount ?? row.totalPrice ?? 0),
  );
  const gap = listPreviewAmountModeGap.value;
  if (!(gap > 0)) {
    return lineSum;
  }
  const afterGap = sumMoneyThenSettle([lineSum, -gap]);
  if (afterGap < 0) {
    return 0;
  }
  return afterGap;
});

/** 患者信息栏费用摘要：与待收明细同源；金额试算优惠同步进待收/折扣 */
const chargePatientFeeSummary = computed(() => {
  if (!selectedEncounterId.value) {
    return null;
  }
  const base = summarizeOutpatientChargeFeeAmounts(
    pendingItems.value,
    isOutpatientChargeItemSettled,
    {
      discountFeatureEnabled: discountFeatureEnabled.value,
      // 抹零整单优惠在支付头，患者栏已收/折扣须带结算摘要扣减（禁止摊行折后价）
      settlementInsuranceOptions: settlementInsuranceOptions.value,
    },
  );
  if (!base) {
    return null;
  }
  const gap = listPreviewAmountModeGap.value;
  if (!(gap > 0)) {
    return base;
  }
  const pendingAfterGap = sumMoneyThenSettle([base.pendingCollectionAmount, -gap]);
  return {
    pendingCollectionAmount: pendingAfterGap < 0 ? 0 : pendingAfterGap,
    collectedAmount: base.collectedAmount,
    discountGapAmount: sumMoneyThenSettle([base.discountGapAmount, gap]),
  };
});

/** 主区收费明细：按收费单分组后全量展示（遗留逻辑，待收 Tab 已改用扁平待送行） */
const displayedPendingItems = computed(() => buildChargeDetailTableRows(pendingItems.value));

/** 待收 Tab 底表：仅未结算行 */
const pendingTabBaseRows = computed(() =>
  pendingItems.value.filter((row) => isPendingChargeItemSelectable(row)),
);

/** 待收 Tab 表格数据：带支付单号等装饰字段 */
const pendingTabTableRows = computed(() => buildChargeDetailTableRows(pendingTabBaseRows.value));

/** 病种备案起止悬浮文案；无起止则空（不弹提示） */
function formatDisePeriodTooltip(row: PendingChargeItemRowDto): string {
  const begin = String(row.diseBeginDate ?? '').trim();
  const end = String(row.diseEndDate ?? '').trim();
  if (!begin && !end) {
    return '';
  }
  if (begin && end) {
    return `备案有效期 ${begin} ~ ${end}`;
  }
  if (begin) {
    return `备案开始 ${begin}`;
  }
  return `备案结束 ${end}`;
}

/** 单价列：空值 --，有值 ¥xx.xx */
function formatUnitPriceDisplay(row: PendingChargeItemRowDto): string {
  const raw = row.unitPrice;
  if (raw === null || raw === undefined || raw === '') {
    return '--';
  }
  return `¥${formatMoney(raw)}`;
}



/** 待收分项汇总行（仅当前勾选类型，动态条数） */
interface ChargeCategoryBoardRow {
  amount: number;
  count: number;
  label: string;
}

/** 钱板分项：按勾选实时汇总，有几类出几类；只展示不可点 */
const pendingCategoryBoardRows = computed((): ChargeCategoryBoardRow[] => {
  const selectedBucket = new Map<string, { amount: number; count: number }>();
  // 只聚合已勾选行，避免未选类型占位
  for (const row of selectedChargeRows.value) {
    const label = String(row.chargeCategoryDisplay ?? '').trim() || '其他';
    const piece = Number(row.discountedAmount ?? row.totalPrice ?? 0);
    const prev = selectedBucket.get(label) ?? { amount: 0, count: 0 };
    selectedBucket.set(label, {
      amount: sumMoneyThenSettle([prev.amount, piece]),
      count: prev.count + 1,
    });
  }
  return [...selectedBucket.entries()]
    .map(([label, hit]) => ({
      amount: hit.amount,
      count: hit.count,
      label,
    }))
    .sort((a, b) => {
      if (b.amount !== a.amount) {
        return b.amount - a.amount;
      }
      return a.label.localeCompare(b.label, 'zh-CN');
    });
});

/** 勾选优惠差额（原价 − 折后） */
const selectedDiscountGap = computed(() => {
  const gap = sumMoneyThenSettle([selectedChargeSum.value, -selectedDiscountedSum.value]);
  if (gap <= 0.000_001) {
    return 0;
  }
  return gap;
});

/** 预结算成功后的个人现金（确认收费按钮旁展示；右侧医保分担区已去掉） */
const pendingInsuranceCashPay = computed(() => {
  const snap = preSettleSnapshot.value;
  if (!snap?.insurancePreSettled) {
    return null;
  }
  return Number(snap.displayAmount ?? 0);
});

/** 本诊已收合计（优先队列摘要，否则支付记录加总） */
const settledPaymentsTotalAmount = computed(() => {
  if (chargePatientFeeSummary.value) {
    return Number(chargePatientFeeSummary.value.collectedAmount ?? 0);
  }
  return sumMoneyThenSettle(
    cashierSettlementPayments.value.map((row) =>
      Number(row.displayAmount ?? row.medfeeSumamt ?? 0),
    ),
  );
});

/** 打开支付记录弹窗（仅弹窗展示，主页不固定支付/单据区） */
function handleOpenPaymentRecords() {
  if (!selectedEncounterId.value) {
    ElMessage.warning('请先选择就诊');
    return;
  }
  paymentRecordsVisible.value = true;
}

const billAmountMismatchContext = computed(() => {
  const snap = preSettleSnapshot.value;
  if (snap) {
    const lineAmounts = settlementPreviews.value.map((preview) => preview.lineAmount ?? 0);
    return {
      lineAmounts,
      paymentAmount: snap.displayAmount ?? 0,
      paymentId:
        snap.paymentDraftId === null || snap.paymentDraftId === undefined
          ? ''
          : String(snap.paymentDraftId),
    };
  }
  return {
    lineAmounts: [],
    paymentAmount: 0,
    paymentId: '',
  };
});

function handleBillBannerFocusAdjust() {
  const table = document.querySelector('.charge-outpatient-workbench .el-table__body-wrapper');
  table?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}

const diagnosisHttp = createDoctorStationDiagnosisHttpClient('/doctorStationDiagnosis');
/** 慢特病备案回填代数：换就诊或清空明细后丢弃过期结果 */
let opspPeriodStampToken = 0;

/**
 * 待收里有慢特病时，按病种名对齐 5301 备案起止日。
 * 查询失败保持原列表，不阻断收银。
 */
async function stampOpspPeriodOnPending(
  items: PendingChargeItemRowDto[],
  encounterId: string,
  patientId: string,
): Promise<PendingChargeItemRowDto[]> {
  if (!items.some((row) => isChronicMedicalTypeCode(row.medTypeCode))) {
    return items;
  }
  if (!encounterId || !patientId) {
    return items;
  }
  const filing = await diagnosisHttp.httpGetPatientOpspFilingDiagnosis({
    encounterId,
    patientId,
  });
  const list = filing?.filingList ?? [];
  return items.map((row) => {
    const period = resolveOpspFilingPeriod(
      {
        medicalTypeCode: row.medTypeCode,
        diseName: row.diseName,
        conditionDefinitionName: row.diseName,
      },
      list,
    );
    return {
      ...row,
      diseBeginDate: period.beginDate || undefined,
      diseEndDate: period.endDate || undefined,
    };
  });
}

const { run: runLoadPending, loading: tableLoading } = useRequest(httpLoadPendingChargeItems, {
  manual: true,
  onSuccess: (data) => {
    const items = data.items ?? [];
    // 折率：库内折后应收→折后价列；抹零：折后价=原价（整单优惠不落行）
    const seeded = seedPersistedDiscountedAmounts(items);
    pendingItems.value = seeded;
    accountSwitchEnabled.value = Boolean(data.accountSwitchEnabled);
    const options = data.settlementInsuranceOptions ?? [];
    settlementInsuranceOptions.value = options;
    // 默认选中须落在收银口径支付单上，避免落到被滤掉的挂号费单
    const cashierIds = new Set(
      items.map((row) => String(row.chargeItemId ?? '').trim()).filter(Boolean),
    );
    const cashierOptions = options.filter((payment) => {
      const boundIds = resolvePaymentBoundChargeItemIds(payment);
      return boundIds.length > 0 && boundIds.some((id) => cashierIds.has(id));
    });
    const preferredId = String(data.settlementInsuranceSummary?.paymentId ?? '').trim();
    const preferredVisible = cashierOptions.some(
      (payment) => String(payment.paymentId ?? '').trim() === preferredId,
    );
    const defaultPaymentId = preferredVisible
      ? preferredId
      : String(cashierOptions[0]?.paymentId ?? '').trim();
    selectedSettlementPaymentId.value = defaultPaymentId;
    if (defaultPaymentId) {
      selectSettledPaymentCard(defaultPaymentId);
    } else {
      selectedSettledPaymentId.value = '';
      selectedSettledPaymentIds.value = [];
    }
    openSettledPaymentDetailsByDefault(cashierOptions);
    const encounterId = selectedEncounterId.value;
    const patientId = String(currentQueueRow.value?.patientId ?? '').trim();
    const token = ++opspPeriodStampToken;
    void stampOpspPeriodOnPending(seeded, encounterId, patientId)
      .then((stamped) => {
        if (token !== opspPeriodStampToken || selectedEncounterId.value !== encounterId) {
          return;
        }
        const periodById = new Map(
          stamped.map((row) => [String(row.chargeItemId), row] as const),
        );
        // 只补起止日，保留期间已写回的折后价
        pendingItems.value = pendingItems.value.map((row) => {
          const hit = periodById.get(String(row.chargeItemId));
          if (!hit) {
            return row;
          }
          return {
            ...row,
            diseBeginDate: hit.diseBeginDate,
            diseEndDate: hit.diseEndDate,
          };
        });
      })
      .catch(() => {
        // 备案查询失败不改已展示的待收明细
      });
    void selectAllPendingRowsInGrid(pendingTabBaseRows.value);
    void refreshPendingDiscountedAmounts();
  },
});

/** 拉取待收/已结队列 */
const loadChargeQueue = async () => {
  queueLoading.value = true;
  try {
    const body = {
      endDate: undefined as string | undefined,
      keyword: keyword.value.trim() || undefined,
      pageNo: queuePager.pageNo,
      pageSize: queuePager.pageSize,
      queueTabCode: queueTabCode.value,
      startDate: undefined as string | undefined,
    };
    const range = dateRange.value;
    if (range?.[0] && range[1]) {
      // 起止日各自落到本地日历日边界，避免漏当天首尾时段
      body.startDate = getLocalDayRangeDateTimeStrings(range[0]).startDate;
      body.endDate = getLocalDayRangeDateTimeStrings(range[1]).endDate;
    }
    const res = await httpPageOutpatientChargeQueue(body);
    const { content, totalCount } = parsePagedRowsFromApiData<ChargeQueueRowDto>(res);
    queueRecords.value = content;
    queueTotal.value = totalCount;
  } finally {
    queueLoading.value = false;
  }
};

/** 按当前选中就诊刷新待收明细 */
const loadPendingForSelectedEncounter = async () => {
  const eid = selectedEncounterId.value;
  if (!eid) {
    pendingItems.value = [];
      opspPeriodStampToken += 1;
    accountSwitchEnabled.value = false;
    settlementInsuranceOptions.value = [];
    selectedSettlementPaymentId.value = '';
    paymentRecordsVisible.value = false;
    selectedChargeRows.value = [];
    selectedSettledPaymentIds.value = [];
    void nextTick(() => {
      pendingTableRef.value?.clearSelection();
    });
    return;
  }
  const paymentId = String(currentQueueRow.value?.paymentId ?? '').trim() || undefined;
  await runLoadPending({
    encounterId: eid,
    includePriceExtension: true,
    paymentId,
  });
};

/** 关键字/日期变更后回到第一页再查队列 */
const resetQueuePageAndLoad = () => {
  queuePager.pageNo = 1;
  void loadChargeQueue();
};

const debouncedQueueReload = useDebounceFn(resetQueuePageAndLoad, 400);

watch(keyword, () => {
  debouncedQueueReload();
});

watch(dateRange, () => {
  debouncedQueueReload();
});

watch(cashierDiscountZhe, () => {
  debouncedDiscountPreview();
});

watch(cashierDiscountAmountYuan, () => {
  debouncedDiscountPreview();
});

watch(
  selectedChargeRows,
  () => {
    // 仅「有勾选且含非自费费用性质」时清优惠；空选不清，避免折后试算丢选误清方案
    const pendingSelected = selectedChargeRows.value.filter(
      (row) => !isOutpatientChargeItemSettled(row),
    );
    if (
      selectedDiscountBusNo.value &&
      pendingSelected.length > 0 &&
      !pendingSelected.every((row) => isPendingChargeItemSelfPayFeeNature(row))
    ) {
      clearDiscountSelection();
      debouncedDiscountPreview();
      return;
    }
    // 金额/抹零按勾选行重算整单优惠，避免勾选变化后折后合计仍扣旧 gap
    if (!showCashierDiscountAmount.value) {
      return;
    }
    if (cashierDiscountAmountYuan.value === null || cashierDiscountAmountYuan.value === undefined) {
      return;
    }
    debouncedDiscountPreview();
  },
  { deep: true },
);

watch(discountFeatureEnabled, (enabled) => {
  if (!enabled) {
    return;
  }
  void nextTick(async () => {
    await selectAllPendingRowsInGrid(pendingTabBaseRows.value);
    await refreshPendingDiscountedAmounts();
  });
});

watch(queueTabCode, () => {
  resetQueuePageAndLoad();
});

watch(selectedEncounterId, () => {
  preSettleSnapshot.value = null;
  settlementInsuranceBalc.value = null;
  settlementInsuranceOptions.value = [];
  selectedSettlementPaymentId.value = '';
  paymentRecordsVisible.value = false;
  lockedChargeItemIds.value = [];
  lockedCashierDiscountRate.value = null;
  lockedDiscountPackageBusNo.value = null;
  lockedCashierDiscountAmount.value = null;
  // 换患者：折扣套餐必须回到空（不打折），禁止沿用上一笔已选套餐
  clearDiscountSelection();
  selectedChargeRows.value = [];
  selectedSettledPaymentIds.value = [];
  selectedSettledPaymentId.value = '';
  settledDetailOpenIds.value = new Set();
  void loadPendingForSelectedEncounter();
});

watch(centerTabCode, (tab) => {
  if (tab === CENTER_TAB.PENDING && selectedEncounterId.value) {
    // 从已收切回待收时，表格可能刚挂载，补一次默认全选
    void nextTick(() => {
      if (selectedChargeRows.value.length === 0 && pendingTabBaseRows.value.length > 0) {
        void selectAllPendingRowsInGrid(pendingTabBaseRows.value);
        return;
      }
      if (selectedChargeRows.value.length > 0) {
        applyPendingElTableSelection(selectedChargeRows.value);
      }
    });
  }
});

/**
 * 队列金额转展示数字；非法按 0，避免 NaN 污染待收推算。
 *
 * @param value 队列金额字段
 */
function toQueueMoneyNumber(value: null | number | string | undefined): number {
  if (value === null || value === undefined || value === '') {
    return 0;
  }
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : 0;
}

/**
 * 由费用总额与已付推算待收：总额 − 已付，下限 0。
 *
 * @param row 收费队列行
 */
function resolveQueuePendingAmount(row: ChargeQueueRowDto): number {
  const total = toQueueMoneyNumber(row.totalAmount);
  const paid = toQueueMoneyNumber(row.paidAmount);
  const pending = total - paid;
  return pending > 0 ? pending : 0;
}

/** 队列行映射为患者卡片（金额与险种进主视线） */
const mapToBillingPatientCard = (row: ChargeQueueRowDto): BillingPatientCardPatient => {
  const settled = row.queueLabelCode === QUEUE_TAB.SETTLED;
  const paid = toQueueMoneyNumber(row.paidAmount);
  const pending = resolveQueuePendingAmount(row);
  const feeLines: BillingPatientCardPatient['feeLines'] = [];
  // 待收优先；已结或有实收时补已收行，便于半结患者一眼看完
  if (!settled && pending > 0.000001) {
    feeLines.push({
      label: '待收',
      amountText: `¥${formatPatientFeeMoney(pending)}`,
      tone: 'pending',
    });
  }
  if (paid > 0.000001) {
    feeLines.push({
      label: '已收',
      amountText: `¥${formatPatientFeeMoney(paid)}`,
      tone: settled ? 'settled' : 'muted',
    });
  }
  if (settled && feeLines.length === 0) {
    const fallback = toQueueMoneyNumber(row.totalAmount);
    feeLines.push({
      label: '已收',
      amountText: `¥${formatPatientFeeMoney(fallback)}`,
      tone: 'settled',
    });
  }
  if (!settled && feeLines.length === 0) {
    feeLines.push({
      label: '待收',
      amountText: `¥${formatPatientFeeMoney(toQueueMoneyNumber(row.totalAmount))}`,
      tone: 'pending',
    });
  }
  return {
    id: row.encounterId,
    patientName: row.patientName,
    gender: chargeQueueGenderDisplay(row),
    ageText: row.ageText ?? undefined,
    // 收费队列不展示就诊号/业务号，避免侧栏拥挤；退费页卡片仍可带号
    chargeStatusCode: settled ? 'SETTLED' : 'PLANNED',
    chargeStatus: settled ? '已结算' : '待收费',
    visitDepartment: row.organizationName ?? '—',
    visitTime: row.startTime ?? '—',
    visitType: 'outpatient',
    doctorName: row.doctorName ?? undefined,
    insuranceType: row.contractDisplay?.trim() || undefined,
    insutype: row.insutype ?? undefined,
    feeLines,
  };
};

/** 选中卡片切换当前就诊；再次点击已选患者仍刷新待收明细（避免 ref 不变导致 watch 不触发） */
const handleChoosePatient = (patient: BillingPatientCardPatient) => {
  const id = patient.id;
  // 已结算默认进「已收」；待收费进「待收」，避免停在空的另一侧
  centerTabCode.value =
    patient.chargeStatusCode === 'SETTLED' ? CENTER_TAB.SETTLED : CENTER_TAB.PENDING;
  if (selectedEncounterId.value === id) {
    preSettleSnapshot.value = null;
    settlementInsuranceBalc.value = null;
    lockedChargeItemIds.value = [];
    lockedCashierDiscountRate.value = null;
    selectedChargeRows.value = [];
    selectedSettledPaymentIds.value = [];
    void loadPendingForSelectedEncounter();
    return;
  }
  selectedEncounterId.value = id;
};

/** 手工刷新队列 */
const handlePatientQueueRefresh = () => {
  void loadChargeQueue();
};

/** 分页切换 */
const handleQueuePageChange = () => {
  void loadChargeQueue();
};

/** 待收 Tab 勾选变更：逐行勾选，慢特病仍限同一病种 */
const handlePendingTabSelectionChange = (selection: PendingChargeItemRowDto[]) => {
  if (syncingChargeSelection.value) {
    return;
  }
  const preferredKey = singleSelectedInsuranceGroupKey(selectedChargeRows.value);
  const kept = keepSingleInsuranceDiseaseRows(selection, preferredKey);
  const diseaseHint = buildPerDiseaseSettleHint(collectInsuranceDiseaseLabels(selection));
  if (kept.length !== selection.length && diseaseHint) {
    ElMessage.warning(diseaseHint);
  }
  applyPendingTabSelection(kept);

  const keptIds = new Set(kept.map((row) => row.chargeItemId));
  const rawIds = new Set(selection.map((row) => row.chargeItemId));
  const needsSync =
    keptIds.size !== rawIds.size || [...keptIds].some((id) => !rawIds.has(id));
  if (needsSync) {
    syncingChargeSelection.value = true;
    applyPendingElTableSelection(kept);
    void nextTick(() => {
      syncingChargeSelection.value = false;
    });
  }
};

/** 收费状态：按枚举 code 映射标签；未知 code 时回退接口 statusText */
const chargeItemStatusTag = (row: PendingChargeItemRowDto) => {
  const code = row.statusCode?.trim() ?? '';
  const mapped = code ? CHARGE_ITEM_STATUS_LABEL_TAG[code.toUpperCase()] : undefined;
  if (mapped) {
    return mapped;
  }
  const text = row.statusText?.trim();
  if (text) {
    return { label: text, tagType: 'info' as const };
  }
  if (code) {
    return { label: code, tagType: 'info' as const };
  }
  return { label: '--', tagType: 'info' as const };
};

const switchAccountLoading = ref(false);

/** 勾选明细转自费：将所选待收行 accountId 切至自费账户（IF-OPC-05） */
const handleSwitchSelfPay = async () => {
  const eid = selectedEncounterId.value;
  if (!eid) {
    ElMessage.warning('请先选择就诊');
    return;
  }
  if (selectedChargeRows.value.length === 0) {
    ElMessage.warning('请勾选需要转自费的费用项');
    return;
  }
  await ElMessageBox.confirm('将勾选的待收费用项切换到自费记账账户，是否继续？', '转自费', {
    cancelButtonText: '取消',
    confirmButtonText: '确定',
    type: 'warning',
  });
  switchAccountLoading.value = true;
  try {
    // 勾选行主键串：保持 string，避免雪花 Long 精度丢失
    const chargeItemIds = selectedChargeRows.value
      .map((row) => String(row.chargeItemId ?? '').trim())
      .filter((id) => id !== '');
    const res = await httpSwitchEncounterChargeItemsToSelfPay({
      encounterId: eid,
      chargeItemIds,
    });
    if (res.success) {
      ElMessage.success('已切换为自费记账');
      await loadPendingForSelectedEncounter();
      return;
    }
    ElMessage.error(resolveOutpatientChargeSwitchAccountMessage(res.messageCode));
  } finally {
    switchAccountLoading.value = false;
  }
};

/** 打开结算前先做预结算，拿到草稿与应收 */
const handleOpenSettlement = async () => {
  const eid = selectedEncounterId.value;
  if (!eid) {
    ElMessage.warning('请先选择就诊');
    return;
  }
  if (selectedChargeRows.value.length === 0) {
    ElMessage.warning('请选择待收费用项');
    return;
  }
  let discountFields: ReturnType<typeof resolveCashierDiscountRequestFields>;
  try {
    discountFields = resolveCashierDiscountRequestFields();
  } catch (error) {
    const message = error instanceof Error ? error.message : '折扣值不合法';
    ElMessage.warning(message);
    return;
  }
  const rows = selectedChargeRows.value;
  // 多个慢特病须分次 2206/2207；普通门诊多诊断已并成一组
  const diseaseHint = buildPerDiseaseSettleHint(collectInsuranceDiseaseLabels(rows));
  if (countInsuranceSettleGroups(rows) > 1) {
    ElMessage.warning(diseaseHint || '不同慢特病须分开结算，请每次只勾选同一慢特病的明细');
    return;
  }

  // 工伤与省/市医保隔离：工伤走 Win 2201→2206，不读省医保卡、不跑 3101
  const isWorkInjury = selectionIncludesWorkInjuryItems(rows);
  const needChsInsurance = selectionIncludesInsuranceItems(rows) && !isWorkInjury;
  let insuranceMedium: Awaited<ReturnType<typeof chooseOutpatientChargeInsuranceMedium>> = null;
  if (needChsInsurance) {
    insuranceMedium = await chooseOutpatientChargeInsuranceMedium();
    if (!insuranceMedium) {
      return;
    }
  }
  const readCredentialLabel = insuranceMedium
    ? outpatientChargeReadCredentialLabel(insuranceMedium)
    : '读取医保凭证';
  const progressSteps: ChargeProgressStep[] = isWorkInjury
    ? [
        { key: 'pre-settle', label: '工伤预结算（9102→2206）' },
        { key: 'open-dialog', label: '打开结算确认' },
      ]
    : needChsInsurance
      ? [
          { key: 'read-card', label: readCredentialLabel },
          { key: 'person-1101', label: '核验参保人员信息（1101）' },
          { key: 'detail-audit', label: '医保事前提醒（3101）' },
          { key: 'pre-settle', label: '医保预结算通信（2201→2206）' },
          { key: 'open-dialog', label: '打开结算确认' },
        ]
      : [
          { key: 'pre-settle', label: '生成支付草稿与应收' },
          { key: 'open-dialog', label: '打开结算确认' },
        ];

  preSettleLoading.value = true;
  openChargeProgress('确认收费处理中', progressSteps, '正在准备…');
  await nextTick();
  let openSettlementAfterProgress = false;
  let pendingWorkInjuryFilingGuide = false;
  try {
    let insuranceCtx: Awaited<ReturnType<typeof resolveOutpatientChargeInsuranceContext>> = null;
    settlementInsuranceBalc.value = null;

    if (needChsInsurance && insuranceMedium) {
      insuranceCtx = await resolveOutpatientChargeInsuranceContext(rows, {
        medium: insuranceMedium,
        // Gate：把当前队列患者传给读卡核验（BR-OPC-035）
        patient: {
          idCard: currentQueueRow.value?.idCard,
          patientName: currentQueueRow.value?.patientName,
        },
        onPhase: (phase) => {
          if (phase === 'plugin' || phase === 'read-card') {
            setChargeProgressStep(0, outpatientChargeReadCredentialHint(insuranceMedium));
            return;
          }
          setChargeProgressStep(1, '正在核验参保人员信息（1101）…');
        },
      });
      if (!insuranceCtx?.psnNo) {
        ElMessage.warning(outpatientChargeReadCredentialFailHint(insuranceMedium));
        return;
      }
      settlementInsuranceBalc.value =
        insuranceCtx.balc === undefined || insuranceCtx.balc === null || insuranceCtx.balc === ''
          ? null
          : insuranceCtx.balc;
    }

    if (needChsInsurance && insuranceCtx) {
      setChargeProgressStep(2, '医保事前提醒分析中（3101），请稍候…');
      const resolved = await resolveInsuranceContractById(insuranceCtx.contractId);
      try {
        const { continued } = await runOpDetailAuditGate({
          params: {
            encounterId: eid,
            chargeItemIds: rows.map((r) => r.chargeItemId),
            contractId: insuranceCtx.contractId,
            contractBusNo: resolved?.contractBusNo,
            trigScen: '7',
            psnNo: insuranceCtx.psnNo,
            insuplcAdmdvs: insuranceCtx.insuplcAdmdvs,
            insutype: insuranceCtx.insutype,
            // 结算补慢病 2201 时用读卡原样凭证
            mdtrtCertType: insuranceCtx.ybMediumType,
            mdtrtCertNo: insuranceCtx.ybCardInfo,
          },
          dialogRef: detailAuditDialogRef,
        });
        if (!continued) {
          ElMessage.info('已按事前提醒返回修改，未继续预结算');
          return;
        }
      } catch (error) {
        const message = error instanceof Error ? error.message : '事前提醒失败';
        ElMessage.error(message);
        return;
      }
    }

    const preSettleStepIndex = isWorkInjury ? 0 : needChsInsurance ? 3 : 0;
    const openDialogStepIndex = isWorkInjury ? 1 : needChsInsurance ? 4 : 1;
    setChargeProgressStep(
      preSettleStepIndex,
      isWorkInjury
        ? '工伤预结算通信中（9102→2206），请稍候…'
        : needChsInsurance
          ? '医保预结算通信中（2201→2206），请稍候…'
          : '正在计算应收并生成支付草稿…',
    );
    const workInjuryContractId = isWorkInjury ? resolveInsuranceContractId(rows) : undefined;
    if (isWorkInjury) {
      workInjuryFilingContractId.value = workInjuryContractId;
    }
    const res = await httpPreSettleOutpatientCharges({
      chargeItemIds: rows.map((r) => r.chargeItemId),
      encounterId: eid,
      ...discountFields,
      ...(insuranceCtx
        ? {
            psnNo: insuranceCtx.psnNo,
            payerCertno: insuranceCtx.payerCertno,
            payerPsnName: insuranceCtx.payerPsnName,
            ybMediumType: insuranceCtx.ybMediumType,
            ybCardInfo: insuranceCtx.ybCardInfo,
            insuplcAdmdvs: insuranceCtx.insuplcAdmdvs,
            insutype: insuranceCtx.insutype,
            contractId: insuranceCtx.contractId,
          }
        : workInjuryContractId
          ? { contractId: workInjuryContractId }
          : {}),
    });
    if (res.settlementComposition === 'WORK_INJURY_INVOKE') {
      setChargeProgressStep(preSettleStepIndex, '工伤医保逐步通信中…');
    }
    preSettleSnapshot.value =
      res.settlementComposition === 'WORK_INJURY_INVOKE'
        ? await runWorkInjuryChargePreSettleInvoke(
            res,
            eid,
            rows.map((r) => r.chargeItemId),
            workInjuryContractId,
          )
        : res;
    setChargeProgressStep(openDialogStepIndex, '预结算完成，即将打开确认窗口…');
    lockedChargeItemIds.value = selectedChargeRows.value.map((r) => r.chargeItemId);
    lockedCashierDiscountRate.value =
      discountFields.cashierDiscountRate === undefined
        ? null
        : discountFields.cashierDiscountRate;
    lockedDiscountPackageBusNo.value =
      discountFields.discountPackageBusNo === undefined
        ? null
        : discountFields.discountPackageBusNo;
    lockedCashierDiscountAmount.value =
      discountFields.cashierDiscountAmount === undefined
        ? null
        : discountFields.cashierDiscountAmount;
    unionPayMakeupCollectMode.value = false;
    const cashPay = Number(preSettleSnapshot.value?.displayAmount ?? 0);
    paymentDetailRows.value = seedCashPaymentDetailRows(
      cashPay,
      resolveCollectPayChannelCode(cashPay, settlementPayChannelOptions.value),
    );
    // 先关进度弹窗再开结算窗，避免同 tick 双 Dialog 互相顶掉
    openSettlementAfterProgress = true;
  } catch (error: unknown) {
    // Win/本地 Error 必弹；HTTP 业务体拦截器已提示时 message 为空，勿用兜底覆盖
    const message = resolveOutpatientPreSettleErrorMessage(error, '预结算失败，请重试');
    const rawMessage = message || extractOutpatientPreSettleRawMessage(error);
    if (message) {
      ElMessage.error(message);
    }
    if (shouldGuideWorkInjuryFiling(rawMessage) && selectedEncounterId.value) {
      // contractId 可能稍后才解析到；先记下，关进度后再开备案窗（避免与进度 Dialog 互顶闪退）
      if (workInjuryFilingContractId.value == null) {
        workInjuryFilingContractId.value = resolveInsuranceContractId(selectedChargeRows.value);
      }
      pendingWorkInjuryFilingGuide = true;
    }
  } finally {
    closeChargeProgress();
    preSettleLoading.value = false;
  }
  if (pendingWorkInjuryFilingGuide) {
    await nextTick();
    // 等进度弹窗关闭动画结束，再开备案（与结算窗同样防互顶）
    await new Promise((resolve) => window.setTimeout(resolve, 200));
    if (workInjuryFilingContractId.value == null) {
      ElMessage.warning('无法打开一键备案：缺少工伤费用性质，请确认已选工伤收费项');
    } else {
      ElMessage.info('请完成门诊工伤备案（类型12）后再确认收费');
      workInjuryFilingDialogRef.value?.openDialog({ autoGuideApproval: true });
    }
  }
  if (openSettlementAfterProgress) {
    await nextTick();
    // 等进度弹窗关闭动画结束，避免两个 AppDialog 互顶导致结算窗不显示
    await new Promise((resolve) => window.setTimeout(resolve, 80));
    insuranceReversedLock.value = false;
    settlementVisible.value = true;
  }
};

/** 银联补收：复用已确认 2207，打开扫码弹窗补收现金段（如 ¥79.06） */
const handleOpenUnionPayMakeupCollect = async () => {
  const eid = selectedEncounterId.value;
  if (!eid) {
    ElMessage.warning('请先选择就诊');
    return;
  }
  if (selectedChargeRows.value.length === 0) {
    ElMessage.warning('请勾选需要银联补收的费用项');
    return;
  }
  await refreshUnionPayCapabilities();
  if (!scanPayEnabled.value) {
    ElMessage.error('请启动本地客户端（Zxplat.Win）并确认银联组件已安装');
    return;
  }
  makeupCollectLoading.value = true;
  openChargeProgress(
    '银联补收准备中',
    [{ key: 'prepare', label: '复用已确认医保结算' }],
    '正在准备…',
  );
  await nextTick();
  try {
    const chargeItemIds = selectedChargeRows.value
      .map((row) => String(row.chargeItemId ?? '').trim())
      .filter((id) => id !== '');
    const res = await httpPrepareUnionPayMakeupCollect({
      encounterId: eid,
      chargeItemIds,
    });
    preSettleSnapshot.value = res;
    lockedChargeItemIds.value = chargeItemIds;
    lockedCashierDiscountRate.value = null;
    unionPayMakeupCollectMode.value = true;
    settlementInsuranceBalc.value = null;
    // 银联补收：预填单行扫码，金额=个人现金待收
    paymentDetailRows.value = seedCashPaymentDetailRows(
      Number(res.displayAmount ?? 0),
      'SCAN_PAY',
    );
    scanCode.value = '';
    scanStatusText.value = '';
    // 半成功：服务端已有 BPC SUCCESS 时预热本机凭证，弹窗锁定勿重复扫码
    let alreadyPaid = false;
    try {
      const orders = (await httpGetBpcOrdersByPayment(res.paymentDraftId)) ?? [];
      const successOrder = orders.find(
        (row) =>
          row.status === 'SUCCESS' &&
          (row.tranType === 'C' || !row.tranType) &&
          row.tradeNo &&
          row.merTradeNo,
      );
      if (successOrder) {
        cacheClientScanResult(res.paymentDraftId, {
          merTradeNo: String(successOrder.merTradeNo ?? ''),
          tradeNo: String(successOrder.tradeNo ?? ''),
          payType: String(successOrder.payType ?? ''),
          respCode: '00',
          respMsg: successOrder.respMsg || '银联已扣款，请补结算',
          txnAmtFen: successOrder.txnAmtFen,
        });
        alreadyPaid = true;
        scanStatusText.value = '银联已扣款，请直接确认补收（不会重复扣款）';
      }
    } catch {
      // 查单失败仍可打开弹窗；确认时再走 submitScanPayment
    }
    insuranceReversedLock.value = false;
    settlementVisible.value = true;
    ElMessage.success(
      alreadyPaid
        ? `银联已扣 ¥${Number(res.displayAmount ?? 0).toFixed(2)}，请直接确认补收`
        : `请扫码补收 ¥${Number(res.displayAmount ?? 0).toFixed(2)}（医保已确认，不再重新结算）`,
    );
  } catch (error) {
    if (!isStaleCrossRoleError(error) && !isUnmappedYbNoComplianceError(error)) {
      const message = error instanceof Error ? error.message : '银联补收准备失败';
      ElMessage.error(message);
    }
  } finally {
    closeChargeProgress();
    makeupCollectLoading.value = false;
  }
};

/** 正式结算：医保 2207（若需）→ 银联扫码 → 院内落账 */
const handleConfirmSettlement = async () => {
  const snap = preSettleSnapshot.value;
  const eid = selectedEncounterId.value;
  if (!snap || !eid) {
    return;
  }
  // 扫码失败已冲正医保：再点确认会按旧现金重扫
  if (insuranceReversedLock.value) {
    ElMessage.warning('医保结算已冲正，请关闭后重新预结算再缴费，勿再次扫码');
    return;
  }
  // 应收为 0（如医保全额覆盖）时无需银联扫码/付款码；有医保时扫码额以 2207 回写为准
  const cashPay = Number(snap.displayAmount ?? 0);
  let payableCash = Number.isFinite(cashPay) ? cashPay : 0;
  const needScanPay =
    payableCash > 0.001 && hasScanPayInCashPaymentRows(paymentDetailRows.value);
  const halfSuccessLocked = hasCachedClientScanSuccess(snap.paymentDraftId);
  // 银联补收半成功：允许空付款码，由 submitScanPayment 查 BPC SUCCESS 复用凭证
  if (
    needScanPay &&
    !halfSuccessLocked &&
    !scanCode.value.trim() &&
    !unionPayMakeupCollectMode.value
  ) {
    ElMessage.warning('请输入付款码');
    return;
  }

  const hasChsInsuranceSettle = Boolean(
    snap.ybChrgBchno ||
      (snap.insuranceGroups?.some((g) => String(g.chrgBchno ?? '').trim()) ?? false),
  );
  const hasInsuranceSettle = Boolean(snap.workInjurySessionId || hasChsInsuranceSettle);
  /** 国家医保 + 扫码：先 2207 再 Win，避免串码超时仍扣银联 */
  const chsBeforeScan = hasChsInsuranceSettle && needScanPay && !snap.workInjurySessionId;

  const progressSteps: ChargeProgressStep[] = [];
  if (snap.workInjurySessionId) {
    progressSteps.push({ key: 'wi-2207', label: '工伤医保正式结算（2207）' });
  }
  if (chsBeforeScan) {
    progressSteps.push({ key: 'yb-2207', label: '医保正式结算（2207）' });
  }
  if (needScanPay) {
    progressSteps.push({ key: 'scan-pay', label: '银联扫码支付' });
  }
  if (hasInsuranceSettle && !snap.workInjurySessionId && !chsBeforeScan) {
    progressSteps.push({ key: 'yb-2207', label: '医保正式结算（2207）' });
  }
  progressSteps.push({ key: 'local-settle', label: '院内落账与出票' });

  confirmSettleLoading.value = true;
  scanStatusText.value = '';
  openChargeProgress('正在确认收费', progressSteps, '请稍候，勿重复点击…');
  await nextTick();
  let step = 0;
  let workInjury2207Done = false;
  let chs2207BeforeScanDone = false;
  try {
    if (snap.workInjurySessionId) {
      setChargeProgressStep(step, '工伤医保正式结算通信中…');
      await runWorkInjuryCharge2207Invoke(
        snap,
        eid,
        lockedChargeItemIds.value,
        resolveInsuranceContractId(selectedChargeRows.value),
      );
      workInjury2207Done = true;
      step += 1;
    }

    const insuranceGroupBchnos =
      snap.insuranceGroups
        ?.map((group) => String(group.chrgBchno ?? '').trim())
        .filter((value) => value.length > 0) ?? [];

    if (chsBeforeScan) {
      setChargeProgressStep(step, '医保正式结算通信中（2207）…');
      const expectedBatches =
        insuranceGroupBchnos.length > 0 ? insuranceGroupBchnos.length : snap.ybChrgBchno ? 1 : 0;
      const ybConfirm = await httpConfirmOutpatientInsuranceBeforeScan({
        paymentDraftId: String(snap.paymentDraftId),
        encounterId: eid,
        ...(insuranceGroupBchnos.length > 0
          ? { ybChrgBchnos: insuranceGroupBchnos }
          : snap.ybChrgBchno
            ? { ybChrgBchno: snap.ybChrgBchno }
            : {}),
      });
      if (expectedBatches > 0 && (ybConfirm?.confirmedBatchCount ?? 0) < expectedBatches) {
        ElMessage.error('医保结算批次不完整，请勿扫码，请重试确认收费');
        return;
      }
      if (ybConfirm?.patientCashAmount != null && ybConfirm.patientCashAmount !== '') {
        const ybCash = Number(ybConfirm.patientCashAmount);
        if (Number.isFinite(ybCash)) {
          payableCash = Math.max(0, ybCash);
        }
      }
      // 2207 后个人现金可能变动：单行改写金额，多行须已对齐否则阻断
      if (!alignCashPaymentRowsToReceivable(paymentDetailRows.value, payableCash)) {
        ElMessage.warning('医保确认后个人现金已变，请关闭后重新预结算并调整支付明细');
        return;
      }
      chs2207BeforeScanDone = true;
      step += 1;
    }

    // Gate：明细合计=应收；扫码至多一条（零元跳过）
    if (payableCash > 0.001) {
      const detailError = validateCashPaymentDetailsAgainstReceivable(
        paymentDetailRows.value,
        payableCash,
      );
      if (detailError) {
        ElMessage.warning(detailError);
        return;
      }
    }

    const scanRowAmount = resolveExclusiveScanPayRowAmount(paymentDetailRows.value);
    let clientScanResult;
    if (needScanPay && scanRowAmount != null && scanRowAmount > 0.001) {
      await refreshUnionPayCapabilities();
      if (!scanPayEnabled.value) {
        ElMessage.error('请启动本地客户端（Zxplat.Win）并确认银联组件已安装');
        return;
      }
      setChargeProgressStep(step, halfSuccessLocked ? '使用已成功银联凭证…' : '等待银联支付结果…');
      scanStatusText.value = halfSuccessLocked ? '银联已扣款，正在补结算…' : '等待支付结果…';
      try {
        const scanOutcome = await submitScanPayment({
          paymentDraftId: snap.paymentDraftId,
          amount: scanRowAmount,
          scanCode: scanCode.value,
        });
        clientScanResult = scanOutcome.clientScanResult;
        scanStatusText.value = `支付成功${scanOutcome.clientScanResult.tradeNo ? `，单号 ${scanOutcome.clientScanResult.tradeNo}` : ''}`;
        step += 1;
      } catch (scanError) {
        // 扫码前已 2207：明确失败则冲正医保；超时/未确认禁止冲正（防已扣款）
        // 银联补收复用已确认结算：禁止冲正
        if (chs2207BeforeScanDone && !unionPayMakeupCollectMode.value) {
          if (isUncertainUnionPayScanFailure(scanError)) {
            insuranceReversedLock.value = true;
            ElMessage.error(UNION_PAY_SCAN_UNCERTAIN_MESSAGE);
            throw scanError;
          }
          try {
            await httpCompensateInsuranceSettlementsByPayment({
              paymentDraftId: String(snap.paymentDraftId),
            });
            insuranceReversedLock.value = true;
            ElMessage.warning('银联支付失败，已冲正医保结算；请关闭后重新预结算，勿在本窗口再次扫码');
          } catch {
            ElMessage.error('银联支付失败，且医保冲正未完成，请联系医保办，勿重复收费');
          }
        }
        throw scanError;
      }
    }

    // 零现金：占位 CASH 金额 0（禁止 SCAN_PAY）；有现金：按组合收款明细提交
    const paymentDetails =
      payableCash > 0.001
        ? buildCashPaymentDetailsForSubmit(paymentDetailRows.value)
        : [
            {
              amount: 0,
              payChannelCode: FALLBACK_DEFAULT_PAY_CHANNEL,
            },
          ];
    setChargeProgressStep(step, hasInsuranceSettle ? '医保确认与院内落账中…' : '院内落账中…');
    const settleBody = {
      billDate: dayjs().format('YYYY-MM-DD HH:mm:ss'),
      chargeItemIds: lockedChargeItemIds.value,
      encounterId: eid,
      outcomeEnum: OUTPATIENT_CHARGE_SETTLE_OUTCOME_COMPLETED,
      paymentDetails,
      paymentDraftId: snap.paymentDraftId,
      ...(lockedCashierDiscountRate.value == null
        ? {}
        : { cashierDiscountRate: lockedCashierDiscountRate.value }),
      ...(lockedDiscountPackageBusNo.value == null
        ? {}
        : { discountPackageBusNo: lockedDiscountPackageBusNo.value }),
      ...(lockedCashierDiscountAmount.value == null
        ? {}
        : { cashierDiscountAmount: lockedCashierDiscountAmount.value }),
      ...(insuranceGroupBchnos.length > 0
        ? { ybChrgBchnos: insuranceGroupBchnos }
        : snap.ybChrgBchno
          ? { ybChrgBchno: snap.ybChrgBchno }
          : {}),
    };
    const payResult = await (clientScanResult
      ? settleWithScanRecovery(
          clientScanResult,
          () =>
            httpConfirmOutpatientChargeSettlement({
              ...settleBody,
              clientScanResult,
            }),
          {
            paymentDraftId: snap.paymentDraftId,
            // 银联退货仅扫码段金额
            refundAmountYuan: scanRowAmount ?? payableCash,
          },
        )
      : httpConfirmOutpatientChargeSettlement(settleBody));
    clearCachedClientScanResult(snap.paymentDraftId);
    ElMessage.success(unionPayMakeupCollectMode.value ? '银联补收成功' : '收费成功');
    settlementVisible.value = false;
    scanCode.value = '';
    scanStatusText.value = '';
    preSettleSnapshot.value = null;
    settlementInsuranceBalc.value = null;
    lockedChargeItemIds.value = [];
    lockedCashierDiscountRate.value = null;
    unionPayMakeupCollectMode.value = false;
    void loadChargeQueue().then(() => loadPendingForSelectedEncounter());
    schedulePrintChargeReceipt({
      encounterId: eid,
      paymentId: payResult?.paymentId,
      jobName: '收费小票',
    });
  } catch (error) {
    if (error instanceof ScanSettleRefundedError) {
      ElMessage.warning(error.message);
      scanStatusText.value = '';
      return;
    }
    if (error instanceof ScanSettleIncompleteError) {
      ElMessage.error(error.message);
      scanStatusText.value = '银联已扣款，请补结算或银联退货，勿重复扫码';
      return;
    }
    if (workInjury2207Done) {
      try {
        await runWorkInjuryRefundReverse({
          encounterId: eid,
          originalPaymentId: String(snap.paymentDraftId),
        });
        ElMessage.warning('院内落账失败，已尝试冲正工伤结算；请勿重复收费');
      } catch {
        ElMessage.error('院内落账失败，且工伤冲正未完成，请联系医保办，勿重复收费');
      }
    }
    if (isOutpatientChargeStaleSettlementError(error)) {
      await resetSettlementAfterAdviceChanged();
      return;
    }
    if (!isStaleCrossRoleError(error) && !isUnmappedYbNoComplianceError(error)) {
      const message = error instanceof Error ? error.message : '门诊收费失败';
      ElMessage.error(message);
    }
  } finally {
    closeChargeProgress();
    confirmSettleLoading.value = false;
    if (!settlementVisible.value) {
      scanStatusText.value = '';
    }
  }
};

/** 选中已收支付卡片并同步补打主键 */
function selectSettledPaymentCard(paymentId: null | string | undefined) {
  const id = String(paymentId ?? '').trim();
  selectedSettledPaymentId.value = id;
  selectedSettledPaymentIds.value = id ? [id] : [];
}

/** 已收单据默认展开费用明细（有关联行才展开） */
function openSettledPaymentDetailsByDefault(
  payments: ChargeSettlementInsuranceSummaryDto[],
) {
  const next = new Set<string>();
  for (const payment of payments) {
    const id = String(payment.paymentId ?? '').trim();
    if (!id) {
      continue;
    }
    if (settledPaymentLines(payment).length > 0) {
      next.add(id);
    }
  }
  settledDetailOpenIds.value = next;
}

/** 支付单展示时间 */
function formatSettlementBillTime(billDate: null | string | undefined): string {
  const raw = String(billDate ?? '').trim();
  if (!raw) {
    return '—';
  }
  const parsed = dayjs(raw);
  return parsed.isValid() ? parsed.format('YYYY-MM-DD HH:mm') : raw;
}

/** 已收单据卡头右侧：时间 · 支付方式 · 收款人 */
function settledPaymentMetaText(payment: ChargeSettlementInsuranceSummaryDto): string {
  const parts = [
    formatSettlementBillTime(payment.billDate),
    String(payment.payMethodText ?? '').trim(),
    String(payment.cashierName ?? '').trim(),
  ].filter((part) => part && part !== '—');
  return parts.length > 0 ? parts.join(' · ') : '—';
}

/** 本单实收（优先医疗费总额，避免用个人现金实收冒充整单） */
function settledPaymentRecvAmount(payment: ChargeSettlementInsuranceSummaryDto): number {
  const medfee = Number(payment.medfeeSumamt ?? Number.NaN);
  if (Number.isFinite(medfee) && Math.abs(medfee) > 0.000_001) {
    return medfee;
  }
  return Number(payment.displayAmount ?? 0);
}

/** 本笔优惠合计 */
function settledPaymentDiscountAmount(payment: ChargeSettlementInsuranceSummaryDto): number {
  const discount = Number(payment.cashierDiscountAmount ?? 0);
  if (!Number.isFinite(discount) || discount <= 0.000_001) {
    return 0;
  }
  return discount;
}

/** 原价：有优惠则实收+优惠；否则回落实收 */
function settledPaymentOriginalAmount(payment: ChargeSettlementInsuranceSummaryDto): number {
  const recv = settledPaymentRecvAmount(payment);
  const discount = settledPaymentDiscountAmount(payment);
  if (discount > 0.000_001) {
    return sumMoneyThenSettle([recv, discount]);
  }
  const lineSum = sumMoneyThenSettle(
    settledPaymentLines(payment).map((line) => Number(line.totalPrice ?? 0)),
  );
  if (lineSum > 0.000_001) {
    return lineSum;
  }
  return recv;
}

/** 支付关联明细行（优先 chargeLines，再按主键回落收银台列表） */
function settledPaymentLines(
  payment: ChargeSettlementInsuranceSummaryDto,
): ChargeSettlementPaymentLineDto[] {
  const lines = payment.chargeLines;
  if (lines && lines.length > 0) {
    return lines;
  }
  const ids = payment.chargeItemIds;
  if (!ids || ids.length === 0) {
    return [];
  }
  const idSet = new Set(ids.map((id) => String(id)));
  return pendingItems.value
    .filter((row) => idSet.has(String(row.chargeItemId ?? '')))
    .map((row) => ({
      chargeItemId: row.chargeItemId,
      busNo: row.busNo,
      itemName: row.itemName,
      quantityDisplay: row.quantityDisplay,
      quantityUnit: row.quantityUnit,
      statusCode: row.statusCode,
      statusText: row.statusText,
      totalPrice: row.totalPrice,
      discountAmount: row.discountAmount ?? row.discountedAmount,
    }));
}

/** 明细是否含打折行（用于展开表是否出折后价列） */
function settledPaymentHasLineDiscount(payment: ChargeSettlementInsuranceSummaryDto): boolean {
  return settledPaymentLines(payment).some((line) => {
    const original = Number(line.totalPrice);
    const discounted = Number(line.discountAmount);
    if (!Number.isFinite(original) || !Number.isFinite(discounted)) {
      return false;
    }
    return Math.abs(original - discounted) > 0.000_001;
  });
}

/** 行折后价展示 */
function settledLineDiscountedPrice(line: ChargeSettlementPaymentLineDto): number {
  const raw = line.discountAmount;
  if (raw !== null && raw !== undefined && String(raw).trim() !== '') {
    const n = Number(raw);
    if (Number.isFinite(n)) {
      return n;
    }
  }
  return Number(line.totalPrice ?? 0);
}

/** 已收分项：按收费类别汇总；无类别信息时不展示 */
function settledPaymentCategoryRows(
  payment: ChargeSettlementInsuranceSummaryDto,
): ChargeCategoryBoardRow[] {
  const pendingById = new Map<string, PendingChargeItemRowDto>();
  for (const row of pendingItems.value) {
    const id = String(row.chargeItemId ?? '').trim();
    if (id) {
      pendingById.set(id, row);
    }
  }
  const bucket = new Map<string, { amount: number; count: number }>();
  let hasNamedCategory = false;
  for (const line of settledPaymentLines(payment)) {
    const fromPending = pendingById.get(String(line.chargeItemId ?? '').trim());
    const label = String(fromPending?.chargeCategoryDisplay ?? '').trim() || '其他';
    if (label !== '其他') {
      hasNamedCategory = true;
    }
    const piece = settledLineDiscountedPrice(line);
    const prev = bucket.get(label) ?? { amount: 0, count: 0 };
    bucket.set(label, {
      amount: sumMoneyThenSettle([prev.amount, piece]),
      count: prev.count + 1,
    });
  }
  if (bucket.size === 0) {
    return [];
  }
  // 全部落「其他」说明缺类别快照，宁可不展示假分项
  if (!hasNamedCategory && bucket.size === 1 && bucket.has('其他')) {
    return [];
  }
  return [...bucket.entries()]
    .map(([label, hit]) => ({
      amount: hit.amount,
      count: hit.count,
      label,
    }))
    .sort((a, b) => {
      if (b.amount !== a.amount) {
        return b.amount - a.amount;
      }
      return a.label.localeCompare(b.label, 'zh-CN');
    });
}

/**
 * 已收医保分担视图：基金/统筹/个账/现金 + 余额收前→收后。
 * 余额优先 setlinfo.balc（结算后）；收前 = 余额 + 个账支出。
 */
function settledPaymentInsuranceView(payment: ChargeSettlementInsuranceSummaryDto): null | {
  acct: number;
  afterBalc: null | number;
  beforeBalc: null | number;
  cash: number;
  fund: number;
  pool: number;
} {
  if (payment.insuranceSettled !== true) {
    return null;
  }
  const setl = payment.setlinfo;
  const fund = Number(setl?.fundPaySumamt ?? payment.fundPaySumamt ?? 0);
  const pool = Number(setl?.hifpPay ?? 0);
  const acct = Number(setl?.acctPay ?? payment.acctPay ?? 0);
  const cash = Number(setl?.psnCashPay ?? payment.psnCashPay ?? payment.displayAmount ?? 0);
  const balcRaw = setl?.balc;
  const afterBalc =
    balcRaw === null || balcRaw === undefined || String(balcRaw).trim() === ''
      ? null
      : Number(balcRaw);
  const hasAfter = afterBalc !== null && Number.isFinite(afterBalc);
  const beforeBalc =
    hasAfter && Number.isFinite(acct)
      ? sumMoneyThenSettle([afterBalc as number, acct])
      : null;
  return {
    acct,
    afterBalc: hasAfter ? (afterBalc as number) : null,
    beforeBalc,
    cash,
    fund,
    pool,
  };
}

/** 切换已收单据费用明细展开 */
function toggleSettledPaymentDetail(paymentId: null | string | undefined) {
  const id = String(paymentId ?? '').trim();
  if (!id) {
    return;
  }
  const next = new Set(settledDetailOpenIds.value);
  if (next.has(id)) {
    next.delete(id);
  } else {
    next.add(id);
  }
  settledDetailOpenIds.value = next;
}

/** 已收单据费用明细是否展开 */
function isSettledPaymentDetailOpen(paymentId: null | string | undefined): boolean {
  return settledDetailOpenIds.value.has(String(paymentId ?? '').trim());
}

/** 已收单据卡视图行（避免模板内重复汇总；不含纯挂号费单） */
const settledPaymentCardRows = computed(() =>
  cashierSettlementPayments.value.map((payment) => ({
    categories: settledPaymentCategoryRows(payment),
    discountAmount: settledPaymentDiscountAmount(payment),
    hasLineDiscount: settledPaymentHasLineDiscount(payment),
    insurance: settledPaymentInsuranceView(payment),
    lines: settledPaymentLines(payment),
    metaText: settledPaymentMetaText(payment),
    originalAmount: settledPaymentOriginalAmount(payment),
    payment,
    recvAmount: settledPaymentRecvAmount(payment),
  })),
);

/** 打开支付记录并预选指定支付单 */
function handleOpenPaymentRecordsForPayment(paymentId: string) {
  const id = String(paymentId ?? '').trim();
  if (!id) {
    handleOpenPaymentRecords();
    return;
  }
  selectedSettlementPaymentId.value = id;
  paymentRecordsVisible.value = true;
}

/** 已结算支付单：勾选优先，仅一笔时直接用，否则回落队列上的支付流水 */
function resolveSettledPaymentIdsForPrint(): string[] {
  const cardId = String(selectedSettledPaymentId.value ?? '').trim();
  if (cardId) {
    return [cardId];
  }
  let paymentIds = selectedSettledPaymentIds.value
    .map((id) => String(id ?? '').trim())
    .filter(Boolean);
  if (paymentIds.length > 0) {
    return paymentIds;
  }
  const available = [
    ...new Set(
      displayedPendingItems.value
        .map((row) => String(row.paymentId ?? '').trim())
        .filter(Boolean),
    ),
  ];
  if (available.length === 1) {
    return available;
  }
  if (available.length === 0) {
    const fallback = String(currentQueueRow.value?.paymentId ?? '').trim();
    if (fallback) {
      return [fallback];
    }
  }
  return [];
}

/** 补打收费小票：按主列表勾选的已结算支付单打印 */
async function handleReprintChargeReceipt() {
  const eid = selectedEncounterId.value;
  if (!eid) {
    return;
  }
  const paymentIds = resolveSettledPaymentIdsForPrint();
  if (paymentIds.length === 0) {
    ElMessage.warning('请勾选要补打的已结算收费单');
    return;
  }
  reprintLoading.value = true;
  try {
    // 多笔支付单按勾选顺序逐张补打
    for (const paymentId of paymentIds) {
      selectedSettlementPaymentId.value = paymentId;
      await printChargeReceipt({
        encounterId: eid,
        paymentId,
        jobName: '收费小票（补打）',
      });
    }
  } finally {
    reprintLoading.value = false;
  }
}

/** 打印针式发票：与补打小票同一批已结算支付单 */
async function handlePrintChargeInvoice() {
  const eid = selectedEncounterId.value;
  if (!eid) {
    return;
  }
  const paymentIds = resolveSettledPaymentIdsForPrint();
  if (paymentIds.length === 0) {
    ElMessage.warning('请勾选要打印发票的已结算收费单');
    return;
  }
  invoicePrintLoading.value = true;
  try {
    for (const paymentId of paymentIds) {
      selectedSettlementPaymentId.value = paymentId;
      await printChargeInvoice({
        encounterId: eid,
        paymentId,
        jobName: '门诊收费发票',
      });
    }
  } finally {
    invoicePrintLoading.value = false;
  }
}

/** 打印门诊患者费用清单：与补打小票同一批已结算支付单；慢病标题由后端 documentTitle 切换 */
async function handlePrintChargeFeeList() {
  const eid = selectedEncounterId.value;
  if (!eid) {
    return;
  }
  const paymentIds = resolveSettledPaymentIdsForPrint();
  if (paymentIds.length === 0) {
    ElMessage.warning('请勾选要打印费用清单的已结算收费单');
    return;
  }
  feeListPrintLoading.value = true;
  try {
    for (const paymentId of paymentIds) {
      selectedSettlementPaymentId.value = paymentId;
      await printChargeFeeList({
        encounterId: eid,
        paymentId,
      });
    }
  } finally {
    feeListPrintLoading.value = false;
  }
}

onMounted(() => {
  void (async () => {
    try {
      const init = await httpLoadChargePageInit({});
      payChannelOptions.value = optionDtosToPayChannelOptions(init.paymentChannelOptions);
      discountFeatureEnabled.value = Boolean(init.discountFeatureEnabled);
      discountPackages.value = Array.isArray(init.discountPackages) ? init.discountPackages : [];
      // 套餐列表到位后仍强制空选，禁止 EP 把空串当成已选首项
      clearDiscountSelection();
    } catch {
      payChannelOptions.value = [...OUTPATIENT_CHARGE_PAY_CHANNEL_OPTIONS];
      discountFeatureEnabled.value = false;
      discountPackages.value = [];
      clearDiscountSelection();
    }
    await refreshUnionPayCapabilities();
  })();
  void loadChargeQueue();
});
</script>

<template>
  <div class="charge-outpatient-page flex h-full min-h-0 flex-col overflow-hidden">
    <StationTriPaneLayout
      :show-right="false"
      :show-footer="false"
      class="charge-outpatient-workbench min-h-0 flex-1"
      left-track="minmax(300px, 320px)"
      left-track-lg="minmax(312px, 328px)"
      center-track="minmax(0, 1fr)"
    >
      <template #left>
        <div class="charge-queue-pane flex h-full min-h-0 flex-col overflow-hidden">
          <div class="charge-queue-head shrink-0">
            <SectionTitle title="患者队列" />
            <div class="charge-queue-query">
              <SelectFuzzyInput
                v-model="keyword"
                placeholder="姓名 / 业务号"
                full-width
              />
              <ElRadioGroup v-model="queueTabCode" class="charge-queue-query__status">
                <ElRadio :value="QUEUE_TAB.PENDING">待收费</ElRadio>
                <ElRadio :value="QUEUE_TAB.SETTLED">已结算</ElRadio>
                <ElRadio :value="QUEUE_TAB.ALL">全部</ElRadio>
              </ElRadioGroup>
              <div class="charge-queue-query__date-row">
                <ElDatePicker
                  v-model="dateRange"
                  type="daterange"
                  value-format="YYYY-MM-DD"
                  format="MM-DD"
                  start-placeholder="开始"
                  end-placeholder="结束"
                  unlink-panels
                  clearable
                  class="charge-queue-query__date"
                  :shortcuts="dateRangeShortcuts"
                />
                <ElButton
                  type="default"
                  title="刷新患者列表"
                  :loading="queueLoading"
                  @click="handlePatientQueueRefresh"
                >
                  <RotateCw class="h-4 w-4" />
                </ElButton>
              </div>
            </div>
          </div>
          <div class="charge-patient-scroll min-h-0 flex-1 overflow-y-auto">
            <template v-if="queueRecords.length === 0">
              <div class="py-8 text-center text-sm text-[var(--el-text-color-placeholder)]">
                暂无就诊记录，可放宽日期或切换页签
              </div>
            </template>
            <BillingPatientCard
              v-for="row in queueRecords"
              :key="row.encounterId"
              :patient="mapToBillingPatientCard(row)"
              :selected="row.encounterId === selectedEncounterId"
              @select="handleChoosePatient"
            />
          </div>
          <div class="charge-queue-pager shrink-0">
            <ElPagination
              v-model:current-page="queuePager.pageNo"
              v-model:page-size="queuePager.pageSize"
              :disabled="queueLoading"
              :pager-count="5"
              :total="queueTotal"
              layout="total, prev, pager, next"
              @current-change="handleQueuePageChange"
            />
          </div>
        </div>
      </template>

      <template #center>
        <div class="charge-center-pane flex h-full min-h-0 flex-col overflow-hidden">
          <EinvoiceBillAmountMismatchBanner
            :line-amounts="billAmountMismatchContext.lineAmounts"
            :payment-amount="billAmountMismatchContext.paymentAmount"
            :payment-id="billAmountMismatchContext.paymentId"
            @focus-adjust="handleBillBannerFocusAdjust"
          />
          <div class="charge-center-patient-strip">
            <span class="charge-center-patient-strip__name">
              {{ currentQueueRow?.patientName || '—' }}
            </span>
            <span class="charge-center-patient-strip__meta">
              {{ chargeQueueGenderDisplay(currentQueueRow) }}
              <template v-if="currentQueueRow?.ageText">
                · {{ currentQueueRow.ageText }}
              </template>
            </span>
            <span
              v-if="currentQueueRow?.contractDisplay?.trim()"
              class="charge-center-patient-strip__chip"
            >
              {{ currentQueueRow.contractDisplay.trim() }}
            </span>
            <InsutypeCashierTag :insutype="currentQueueRow?.insutype" />
            <span class="charge-center-patient-strip__meta">
              业务号
              <b>{{ currentQueueRow?.encounterBusNo || '—' }}</b>
            </span>
            <span class="charge-center-patient-strip__meta">
              {{ currentQueueRow?.organizationName || '—' }} ·
              {{ currentQueueRow?.doctorName || '—' }}
            </span>
          </div>

          <ElTabs v-model="centerTabCode" class="charge-center-tabs min-h-0 flex-1">
            <ElTabPane :name="CENTER_TAB.PENDING">
              <template #label>
                待收
                <em v-if="pendingTabBaseRows.length > 0" class="charge-center-tab-count">
                  {{ pendingTabBaseRows.length }}
                </em>
              </template>
              <div class="charge-pending-panel">
                <p
                  v-if="multiDiseaseSettleHint"
                  class="charge-pending-disease-hint"
                  role="status"
                >
                  {{ multiDiseaseSettleHint }}
                </p>

                <div class="charge-pending-split">
                  <div class="charge-pending-detail">
                    <div class="charge-pending-table-bar">
                      <span class="charge-pending-table-bar__hint">
                        <template v-if="selectedChargeRows.length > 0">
                          已选 {{ selectedChargeRows.length }} /
                          {{ pendingTabBaseRows.length }} 项
                        </template>
                        <template v-else>未勾选，请勾选后收费</template>
                      </span>
                      <div class="charge-pending-table-bar__acts">
                        <ElButton
                          text
                          :disabled="
                            !selectedEncounterId ||
                            !accountSwitchEnabled ||
                            selectedChargeRows.length === 0 ||
                            switchAccountLoading
                          "
                          :loading="switchAccountLoading"
                          @click="handleSwitchSelfPay"
                        >
                          转自费
                        </ElButton>
                        <ElButton
                          text
                          :disabled="!selectedEncounterId || selectedChargeRows.length === 0"
                          @click="handleOpenUnionPayMakeupCollect"
                        >
                          银联补收
                        </ElButton>
                      </div>
                    </div>

                    <div class="charge-detail-wrapper charge-pending-table">
                      <L2ListShell :show-pagination="false">
                        <ElTable
                          :key="`${selectedEncounterId || 'no-encounter'}-${discountFeatureEnabled ? 'discount' : 'plain'}-pending`"
                          ref="pendingTableRef"
                          v-loading="tableLoading"
                          class="h-full"
                          height="100%"
                          :data="pendingTabTableRows"
                          border
                          stripe
                          row-key="chargeItemId"
                          :header-cell-style="{
                            background: '#f5f7fa',
                            color: 'var(--el-text-color-primary)',
                            fontWeight: '600',
                            fontSize: '14px',
                            borderColor: '#b0b5bf',
                          }"
                          :cell-style="{
                            borderColor: '#b0b5bf',
                            color: 'var(--el-text-color-primary)',
                            fontSize: '14px',
                          }"
                          @selection-change="handlePendingTabSelectionChange"
                        >
                          <ElTableColumn
                            type="selection"
                            width="48"
                            align="center"
                            :selectable="isPendingChargeItemSelectable"
                          />
                          <ElTableColumn
                            prop="itemName"
                            label="收费项目"
                            min-width="160"
                            align="left"
                            header-align="left"
                            show-overflow-tooltip
                          >
                            <template #default="{ row }">
                              {{ dashText(row.itemName) }}
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="quantityDisplay"
                            label="数量"
                            width="88"
                            align="right"
                            header-align="right"
                            show-overflow-tooltip
                          >
                            <template #default="{ row }">
                              {{ formatQuantityDisplay(row) }}
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="chargeCategoryDisplay"
                            label="医疗类型"
                            min-width="96"
                            align="center"
                            show-overflow-tooltip
                          >
                            <template #default="{ row }">
                              {{ dashText(row.chargeCategoryDisplay) }}
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="medicalInsuranceCode"
                            label="医保编码"
                            min-width="120"
                            align="center"
                            show-overflow-tooltip
                          >
                            <template #default="{ row }">
                              {{ dashText(row.medicalInsuranceCode) }}
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="chrgitmLvText"
                            label="医保类别"
                            min-width="88"
                            align="center"
                            show-overflow-tooltip
                          >
                            <template #default="{ row }">
                              {{ dashText(row.chrgitmLvText) }}
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="feeNatureDisplay"
                            label="费用性质"
                            min-width="120"
                            align="center"
                            show-overflow-tooltip
                          >
                            <template #default="{ row }">
                              <InsutypeCashierTag :insutype="row.insutype" />
                              <span v-if="!formatInsutypeCashierLabel(row.insutype)">--</span>
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="medTypeDisplay"
                            label="就诊类型"
                            min-width="100"
                            align="center"
                            show-overflow-tooltip
                          >
                            <template #default="{ row }">
                              {{ formatMedTypeDisplay(row) }}
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="diseName"
                            label="病种"
                            min-width="120"
                            align="center"
                          >
                            <template #default="{ row }">
                              <ElTooltip
                                :disabled="!formatDisePeriodTooltip(row)"
                                :content="formatDisePeriodTooltip(row)"
                                placement="top"
                              >
                                <span
                                  :class="{
                                    'charge-dise-name--tip': Boolean(
                                      formatDisePeriodTooltip(row),
                                    ),
                                  }"
                                >
                                  {{ dashText(row.diseName) }}
                                </span>
                              </ElTooltip>
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="statusCode"
                            label="收费状态"
                            width="104"
                            align="center"
                            show-overflow-tooltip
                          >
                            <template #default="{ row }">
                              <template
                                v-for="st in [chargeItemStatusTag(row)]"
                                :key="`${row.chargeItemId}-${st.label}`"
                              >
                                <ElTag effect="plain" :type="st.tagType">
                                  {{ st.label === '--' ? '--' : st.label }}
                                </ElTag>
                              </template>
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="unitPrice"
                            label="单价"
                            width="100"
                            align="right"
                            header-align="right"
                          >
                            <template #default="{ row }">
                              <span class="charge-l2-money">
                                {{ formatUnitPriceDisplay(row) }}
                              </span>
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            prop="totalPrice"
                            label="总金额"
                            width="100"
                            align="right"
                            header-align="right"
                          >
                            <template #default="{ row }">
                              <span class="charge-l2-money">
                                ¥{{ formatMoney(row.totalPrice) }}
                              </span>
                            </template>
                          </ElTableColumn>
                          <ElTableColumn
                            v-if="discountFeatureEnabled"
                            prop="discountedAmount"
                            label="折后价"
                            width="100"
                            align="right"
                            header-align="right"
                          >
                            <template #default="{ row }">
                              <span class="charge-l2-money">
                                ¥{{ formatMoney(row.discountedAmount ?? row.totalPrice) }}
                              </span>
                            </template>
                          </ElTableColumn>
                        </ElTable>
                      </L2ListShell>
                    </div>
                  </div>

                  <aside class="charge-settle-rail" aria-label="本单结算">
                    <div class="charge-settle-rail__title is-accent">本单结算</div>

                    <template v-if="selectedChargeRows.length === 0">
                      <p class="charge-settle-rail__empty">
                        勾选费用后显示应收与分项。未勾选不堆空字段。
                      </p>
                    </template>
                    <template v-else>
                      <div class="charge-settle-rail__sum">
                        <div class="charge-settle-rail__kv">
                          <span>原价合计</span>
                          <b>¥{{ formatMoney(selectedChargeSum) }}</b>
                        </div>
                        <div
                          v-if="discountFeatureEnabled"
                          class="charge-settle-rail__kv"
                          :class="{ 'is-off': selectedDiscountGap > 0 }"
                        >
                          <span>优惠合计</span>
                          <b>−¥{{ formatMoney(selectedDiscountGap) }}</b>
                        </div>
                        <div class="charge-settle-rail__kv is-recv">
                          <span>已选应收</span>
                          <strong>
                            ¥{{ formatMoney(selectedDiscountedSum) }}
                          </strong>
                        </div>
                        <div class="charge-settle-rail__kv">
                          <span>已选项目</span>
                          <b>{{ selectedChargeRows.length }} 项</b>
                        </div>
                      </div>

                      <div class="charge-settle-rail__block" aria-label="分项构成">
                        <div class="charge-settle-rail__block-hd">
                          <span class="charge-settle-rail__block-hd-text is-accent">
                            分项构成
                          </span>
                        </div>
                        <div
                          v-for="item in pendingCategoryBoardRows"
                          :key="item.label"
                          class="charge-settle-rail__cat is-static"
                        >
                          <span class="charge-settle-rail__cat-n">
                            {{ item.label }} · {{ item.count }}项
                          </span>
                          <span class="charge-settle-rail__cat-a">
                            ¥{{ formatMoney(item.amount) }}
                          </span>
                        </div>
                      </div>

                      <div
                        v-if="discountFeatureEnabled"
                        class="charge-settle-rail__block charge-settle-rail__block--discount"
                      >
                        <div class="charge-settle-rail__block-hd">
                          <span class="charge-settle-rail__block-hd-text is-accent">
                            折扣优惠
                          </span>
                          <ElButton
                            text
                            :disabled="!selectedDiscountBusNo"
                            @click="handleClearDiscountInline"
                          >
                            清除
                          </ElButton>
                        </div>
                        <div class="charge-discount-inline">
                          <div class="charge-discount-inline__field">
                            <span>优惠方案</span>
                            <ElSelect
                              v-model="selectedDiscountBusNo"
                              class="w-full"
                              clearable
                              filterable
                              placeholder="不打折"
                              :disabled="!discountControlsEnabled"
                              :empty-values="[null, undefined, '']"
                              :value-on-clear="null"
                              @change="handleDiscountPackageChange"
                            >
                              <ElOption
                                v-for="pkg in discountPackages"
                                :key="String(pkg.busNo)"
                                :label="pkg.packageName || pkg.busNo"
                                :value="String(pkg.busNo ?? '')"
                              />
                            </ElSelect>
                          </div>
                          <div
                            v-if="showCashierDiscountZhe"
                            class="charge-discount-inline__field"
                          >
                            <span>
                              {{ discountZheReadonly ? '固定折扣' : '折扣' }}
                            </span>
                            <div class="charge-discount-inline__zhe">
                              <ElInputNumber
                                v-model="cashierDiscountZhe"
                                class="charge-pending-discount-number"
                                :min="0.1"
                                :max="10"
                                :step="0.1"
                                :precision="1"
                                controls-position="right"
                                :disabled="
                                  !discountControlsEnabled || discountZheReadonly
                                "
                                :placeholder="
                                  discountZheReadonly ? '固定折' : '手填折'
                                "
                                @change="handleCashierDiscountZheChange"
                              />
                              <span class="charge-pending-toolbar__label">折</span>
                            </div>
                          </div>
                          <div
                            v-if="showCashierDiscountAmount"
                            class="charge-discount-inline__field"
                          >
                            <span>
                              {{
                                discountAmountReadonly
                                  ? '固定优惠额'
                                  : '优惠金额（元）'
                              }}
                            </span>
                            <ElInputNumber
                              v-model="cashierDiscountAmountYuan"
                              class="charge-pending-discount-number charge-pending-discount-number--wide"
                              :min="0.01"
                              :step="0.01"
                              :precision="2"
                              controls-position="right"
                              :disabled="
                                !discountControlsEnabled || discountAmountReadonly
                              "
                              :placeholder="
                                discountAmountReadonly ? '固定额' : '手填额'
                              "
                              @change="handleCashierDiscountAmountChange"
                            />
                          </div>
                          <p class="charge-discount-inline__hint">
                            <template v-if="!discountControlsEnabled">
                              仅勾选自费项目可打折（按项目费用性质）。
                            </template>
                            <template v-else-if="!selectedDiscountBusNo">
                              不选方案即按原价收费。
                            </template>
                            <template v-else-if="discountSelectionIncomplete">
                              请完善折扣或优惠金额。
                            </template>
                            <template v-else-if="selectedDiscountGap > 0">
                              优惠已计入上方已选应收。
                            </template>
                            <template v-else>填写后自动试算优惠。</template>
                          </p>
                        </div>
                      </div>
                    </template>

                    <div class="charge-settle-rail__foot">
                      <div class="charge-settle-rail__cash">
                        <span>个人现金待收</span>
                        <b>
                          <template v-if="pendingInsuranceCashPay !== null">
                            ¥{{ formatMoney(pendingInsuranceCashPay) }}
                          </template>
                          <template v-else-if="selectedChargeRows.length > 0">
                            ¥{{ formatMoney(selectedDiscountedSum) }}
                          </template>
                          <template v-else>—</template>
                        </b>
                      </div>
                      <ElButton
                        type="primary"
                        class="charge-settle-rail__cta"
                        :disabled="!selectedEncounterId || selectedChargeRows.length === 0"
                        :loading="preSettleLoading"
                        @click="handleOpenSettlement"
                      >
                        确认收费
                      </ElButton>
                    </div>
                  </aside>
                </div>
              </div>
            </ElTabPane>

            <ElTabPane :name="CENTER_TAB.SETTLED">
              <template #label>
                已收
                <em
                  v-if="cashierSettlementPayments.length > 0"
                  class="charge-center-tab-count"
                >
                  {{ cashierSettlementPayments.length }}
                </em>
              </template>
              <div v-loading="tableLoading" class="charge-settled-panel">
                <template v-if="cashierSettlementPayments.length === 0">
                  <p class="charge-tab-empty">暂无成功支付记录</p>
                </template>
                <template v-else>
                  <div class="charge-settled-summary">
                    <span class="charge-settled-summary__lab">本诊已收</span>
                    <strong class="charge-settled-summary__amt">
                      ¥{{ formatMoney(settledPaymentsTotalAmount) }}
                    </strong>
                    <span class="charge-settled-summary__sub">
                      {{ cashierSettlementPayments.length }} 笔支付单
                    </span>
                  </div>
                  <div class="charge-settled-card-list">
                    <article
                      v-for="card in settledPaymentCardRows"
                      :key="String(card.payment.paymentId)"
                      class="charge-settled-doc"
                      :class="{
                        'is-selected':
                          String(selectedSettledPaymentId) ===
                          String(card.payment.paymentId ?? ''),
                        'is-open': isSettledPaymentDetailOpen(card.payment.paymentId),
                      }"
                      @click="selectSettledPaymentCard(card.payment.paymentId)"
                    >
                      <div class="charge-settled-doc__hd">
                        <div class="charge-settled-doc__hd-l">
                          <span class="charge-settled-doc__type">支付单</span>
                          <span class="charge-settled-doc__no">
                            {{ card.payment.paymentNo || card.payment.paymentId || '—' }}
                          </span>
                          <span
                            class="charge-settled-doc__tag"
                            :class="{ 'is-ins': card.payment.insuranceSettled === true }"
                          >
                            {{ card.payment.insuranceSettled === true ? '医保结算' : '自费' }}
                          </span>
                        </div>
                        <span class="charge-settled-doc__meta">{{ card.metaText }}</span>
                      </div>

                      <div class="charge-settled-doc__bd">
                        <div class="charge-settled-split">
                          <div class="charge-settled-split__l">
                            <div class="charge-settled-stack">
                              <div class="charge-settled-hero">
                                <span class="charge-settled-hero__lab">本单实收</span>
                                <strong class="charge-settled-hero__amt">
                                  ¥{{ formatMoney(card.recvAmount) }}
                                </strong>
                              </div>
                              <div class="charge-settled-inline">
                                <span class="charge-settled-inline__piece">
                                  原价
                                  <b>¥{{ formatMoney(card.originalAmount) }}</b>
                                </span>
                                <span
                                  class="charge-settled-inline__piece"
                                  :class="{ 'is-off': card.discountAmount > 0.000001 }"
                                >
                                  优惠
                                  <b>
                                    <template v-if="card.discountAmount > 0.000001">
                                      −¥{{ formatMoney(card.discountAmount) }}
                                    </template>
                                    <template v-else>¥{{ formatMoney(0) }}</template>
                                  </b>
                                </span>
                              </div>
                              <div
                                v-if="card.categories.length > 0"
                                class="charge-settled-inline"
                              >
                                <span class="charge-settled-inline__lab">分项</span>
                                <span
                                  v-for="cat in card.categories"
                                  :key="cat.label"
                                  class="charge-settled-inline__piece"
                                >
                                  {{ cat.label }}
                                  <b>¥{{ formatMoney(cat.amount) }}</b>
                                </span>
                              </div>
                            </div>
                          </div>

                          <div class="charge-settled-split__r">
                            <template v-if="card.insurance">
                              <div class="charge-settled-stack charge-settled-stack--ins">
                                <div class="charge-settled-ins-hd">医保分担</div>
                                <div class="charge-settled-ins-grid">
                                  <div>
                                    <span>基金</span>
                                    <b>¥{{ formatMoney(card.insurance.fund) }}</b>
                                  </div>
                                  <div>
                                    <span>统筹</span>
                                    <b>¥{{ formatMoney(card.insurance.pool) }}</b>
                                  </div>
                                  <div>
                                    <span>个账</span>
                                    <b>¥{{ formatMoney(card.insurance.acct) }}</b>
                                  </div>
                                  <div class="is-cash">
                                    <span>个人现金</span>
                                    <b>¥{{ formatMoney(card.insurance.cash) }}</b>
                                  </div>
                                </div>
                                <div
                                  v-if="
                                    card.insurance.beforeBalc !== null &&
                                    card.insurance.afterBalc !== null
                                  "
                                  class="charge-settled-ins-balc"
                                >
                                  <span>个账余额</span>
                                  <b>
                                    ¥{{ formatMoney(card.insurance.beforeBalc) }}
                                    → ¥{{ formatMoney(card.insurance.afterBalc) }}
                                  </b>
                                </div>
                                <div
                                  v-else-if="card.insurance.afterBalc !== null"
                                  class="charge-settled-ins-balc"
                                >
                                  <span>个账余额</span>
                                  <b>¥{{ formatMoney(card.insurance.afterBalc) }}</b>
                                </div>
                              </div>
                            </template>
                            <template v-else>
                              <div class="charge-settled-stack charge-settled-stack--ins">
                                <div class="charge-settled-ins-hd">结算方式</div>
                                <div class="charge-settled-self">
                                  自费结算
                                  <b>¥{{ formatMoney(card.recvAmount) }}</b>
                                </div>
                              </div>
                            </template>
                          </div>
                        </div>
                      </div>

                      <div class="charge-settled-doc__foot" @click.stop>
                        <button
                          type="button"
                          class="charge-settled-doc__toggle"
                          :aria-expanded="isSettledPaymentDetailOpen(card.payment.paymentId)"
                          @click="toggleSettledPaymentDetail(card.payment.paymentId)"
                        >
                          费用明细（{{ card.lines.length }} 项）·
                          {{
                            isSettledPaymentDetailOpen(card.payment.paymentId)
                              ? '收起'
                              : '展开'
                          }}
                        </button>
                        <div class="charge-settled-doc__acts">
                          <ElButton
                            text
                            :disabled="!selectedEncounterId"
                            :loading="
                              reprintLoading &&
                              String(selectedSettledPaymentId) ===
                                String(card.payment.paymentId)
                            "
                            @click="
                              () => {
                                selectSettledPaymentCard(card.payment.paymentId);
                                void handleReprintChargeReceipt();
                              }
                            "
                          >
                            补打小票
                          </ElButton>
                          <ElButton
                            text
                            :disabled="!selectedEncounterId"
                            :loading="
                              invoicePrintLoading &&
                              String(selectedSettledPaymentId) ===
                                String(card.payment.paymentId)
                            "
                            @click="
                              () => {
                                selectSettledPaymentCard(card.payment.paymentId);
                                void handlePrintChargeInvoice();
                              }
                            "
                          >
                            发票
                          </ElButton>
                          <ElButton
                            text
                            :disabled="!selectedEncounterId"
                            :loading="
                              feeListPrintLoading &&
                              String(selectedSettledPaymentId) ===
                                String(card.payment.paymentId)
                            "
                            @click="
                              () => {
                                selectSettledPaymentCard(card.payment.paymentId);
                                void handlePrintChargeFeeList();
                              }
                            "
                          >
                            费用清单
                          </ElButton>
                          <ElButton
                            text
                            @click="
                              () =>
                                handleOpenPaymentRecordsForPayment(
                                  String(card.payment.paymentId ?? ''),
                                )
                            "
                          >
                            改支付方式
                          </ElButton>
                        </div>
                      </div>

                      <div
                        v-if="isSettledPaymentDetailOpen(card.payment.paymentId)"
                        class="charge-settled-doc__detail"
                        @click.stop
                      >
                        <table v-if="card.lines.length > 0" class="charge-settled-lines">
                          <thead>
                            <tr>
                              <th>项目</th>
                              <th>单据号</th>
                              <th class="is-num">数量</th>
                              <th v-if="card.hasLineDiscount" class="is-num">原价</th>
                              <th class="is-num">
                                {{ card.hasLineDiscount ? '折后价' : '金额' }}
                              </th>
                              <th>状态</th>
                            </tr>
                          </thead>
                          <tbody>
                            <tr
                              v-for="(line, lineIdx) in card.lines"
                              :key="String(line.chargeItemId ?? lineIdx)"
                            >
                              <td>{{ line.itemName || '—' }}</td>
                              <td>{{ line.busNo || '—' }}</td>
                              <td class="is-num">
                                {{
                                  line.quantityDisplay ||
                                  [line.quantityUnit].filter(Boolean).join('') ||
                                  '—'
                                }}
                              </td>
                              <td
                                v-if="card.hasLineDiscount"
                                class="is-num"
                                :class="{
                                  'is-strike':
                                    Math.abs(
                                      Number(line.totalPrice ?? 0) -
                                        settledLineDiscountedPrice(line),
                                    ) > 0.000001,
                                }"
                              >
                                {{ formatMoney(line.totalPrice) }}
                              </td>
                              <td class="is-num">
                                {{ formatMoney(settledLineDiscountedPrice(line)) }}
                              </td>
                              <td>{{ line.statusText || line.statusCode || '—' }}</td>
                            </tr>
                          </tbody>
                        </table>
                        <p v-else class="charge-settled-doc__detail-empty">
                          暂无关联收费明细
                        </p>
                      </div>
                    </article>
                  </div>
                </template>
              </div>
            </ElTabPane>

          </ElTabs>
        </div>
      </template>
    </StationTriPaneLayout>

    <ChargePaymentRecordsDialog
      v-model="paymentRecordsVisible"
      v-model:payment-id="selectedSettlementPaymentId"
      :charge-items="pendingItems"
      :discount-feature-enabled="discountFeatureEnabled"
      :payments="cashierSettlementPayments"
      @revise-channel-success="() => void loadPendingForSelectedEncounter()"
    />

    <ChargeSettlementDialog
      v-model="settlementVisible"
      v-model:payment-detail-rows="paymentDetailRows"
      v-model:scan-code="scanCode"
      :dialog-title="unionPayMakeupCollectMode ? '银联补收' : '确认收费'"
      :primary-button-text="unionPayMakeupCollectMode ? '确认补收' : '确认收费'"
      :loading="confirmSettleLoading"
      :display-amount="preSettleSnapshot?.displayAmount ?? 0"
      :discount-amount-total="
        discountFeatureEnabled ? (preSettleSnapshot?.discountAmountTotal ?? 0) : 0
      "
      :insurance-account-balance="settlementInsuranceBalc"
      :insurance-cvlserv-flag="settlementCvlservFlag"
      :insurance-breakdown-items="settlementInsuranceBreakdown"
      :insurance-reimbursement-source="settlementReimbursementSource"
      :insurance-groups="settlementInsuranceGroups"
      :previews="settlementPreviews"
      :selected-charge-count="lockedChargeItemIds.length"
      :summary-insurance-amount="settlementSummaryInsurance"
      :summary-self-pay-amount="settlementSummarySelfPay"
      :pay-channel-options="settlementPayChannelOptions"
      :scan-pay-enabled="settlementScanPayEnabled"
      :scan-input-locked="settlementScanInputLocked"
      :scan-status-text="scanStatusText"
      @confirm-charge="handleConfirmSettlement"
    />

    <ChargeProgressDialog
      v-model="chargeProgressVisible"
      :title="chargeProgressTitle"
      :steps="chargeProgressSteps"
      :active-index="chargeProgressActiveIndex"
      :detail="chargeProgressDetail"
    />

    <DetailAuditRemindDialog ref="detailAuditDialogRef" warn-type="1" />

    <WorkInjuryFilingDetailDialog
      ref="workInjuryFilingDialogRef"
      :encounter-id="selectedEncounterId"
      :contract-id="workInjuryFilingContractId"
      @completed="ElMessage.success('工伤备案已完成，请重新确认收费')"
    />
  </div>
</template>
