<script setup lang="ts">
import type {
  ChargeSettlementInsuranceSummaryDto,
  ChargeSettlementPaymentLineDto,
  ChargeSettlementSetlinfoDto,
  PendingChargeItemRowDto,
  PreSettleChargeLinePreviewDto,
} from '#/api/outpatient-charge/outpatient-charge.types';

import { computed, ref, watch } from 'vue';

import dayjs from 'dayjs';
import {
  ElButton,
  ElDescriptions,
  ElDescriptionsItem,
  ElEmpty,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { lookupPlatformDictLabelsApi } from '#/chs/api/platform-dict';
import InsuranceReimbursementDetailDialog from '#/chs/components/insurance-reimbursement-detail-dialog.vue';
import { resolveInsuranceOthPayLabel } from '#/chs/composables/build-insurance-reimbursement-detail-rows';
import AppDialog from '#/components/app-dialog.vue';
import SectionTitle from '#/components/layouts/section-title.vue';
import ReviseSelfPayChannelsDialog from '#/components/payment/revise-self-pay-channels-dialog.vue';
import { formatMoneyDisplay } from '#/utils/format/money-scale';

import {
  estimateLineFundPayByProportion,
  type LineFundPayEstimate,
} from './estimate-line-fund-pay';
import { OUTPATIENT_CHARGE_SETLINFO_FIELD_DEFS } from './outpatient-charge.constants';

defineOptions({
  name: 'ChargePaymentRecordsDialog',
});

const props = withDefaults(
  defineProps<{
    /** 用于解析支付单关联明细（收银台当前列表，作回落） */
    chargeItems?: PendingChargeItemRowDto[];
    /** 产品已配置打折时为 true；为 true 时收费明细展示「折后价」列 */
    discountFeatureEnabled?: boolean;
    payments?: ChargeSettlementInsuranceSummaryDto[];
  }>(),
  {
    chargeItems: () => [],
    discountFeatureEnabled: false,
    payments: () => [],
  },
);

const visible = defineModel<boolean>({ required: true });
/** 当前选中支付流水（与父级同步，便于补打等） */
const selectedPaymentId = defineModel<string>('paymentId', { default: '' });

const emit = defineEmits<{
  /** 改支付方式成功：父级应刷新支付记录列表 */
  'revise-channel-success': [];
}>();

const dialogSelectedPaymentId = ref('');
/** 改支付方式弹窗 */
const reviseChannelVisible = ref(false);
/** 报销详情弹窗（已结回看，与确认收费同口径） */
const reimbursementDetailVisible = ref(false);
/**
 * 本弹窗内即时覆盖的支付方式文案（改渠道成功后先写，等父级刷新后以接口为准）。
 * key = paymentId
 */
const localPayMethodTextByPaymentId = ref<Record<string, string>>({});
/** 1901 镜像命中的清算方式/清算类别名称；空串表示尚未命中 */
const clrWayPlatformLabel = ref('');
const clrTypePlatformLabel = ref('');
const paymentRows = computed(() => props.payments ?? []);

/** L2 表头/单元格边框色（对齐药品目录列表） */
const l2TableHeaderCellStyle = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const l2TableCellStyle = { borderColor: '#b0b5bf' } as const;

const selectedPayment = computed(() => {
  const id = dialogSelectedPaymentId.value;
  if (!id) {
    return null;
  }
  return paymentRows.value.find((row) => String(row.paymentId ?? '') === id) ?? null;
});

const showInsuranceSummary = computed(() => selectedPayment.value?.insuranceSettled === true);

const selectedSetlinfo = computed(
  (): ChargeSettlementSetlinfoDto | null => selectedPayment.value?.setlinfo ?? null,
);

/**
 * 患者可读「本次谁付的」：基金分项 + 医保个账 + 个人现金实收（可加总 = 医疗费总额）。
 * 只出院内实收现金一行；医保口径个人现金仅在下方 2206 细项展示，禁止并排以免 13.04+24.80 重复加总。
 */
const patientPayCompositionRows = computed(() => {
  const payment = selectedPayment.value;
  if (!payment) {
    return [];
  }
  const setl = selectedSetlinfo.value;
  const rows: { key: string; label: string; value: number }[] = [];
  const pushIf = (key: string, label: string, raw: null | number | string | undefined) => {
    const n = Number(raw ?? 0);
    if (!Number.isFinite(n) || Math.abs(n) < 0.000001) {
      return;
    }
    rows.push({ key, label, value: n });
  };

  if (setl) {
    pushIf('hifpPay', '基本医保统筹', setl.hifpPay);
    pushIf(
      'othPay',
      resolveInsuranceOthPayLabel({
        medType: payment.medType,
        diseName: payment.diseName,
      }),
      setl.othPay,
    );
    pushIf('cvlservPay', '公务员医疗补助', setl.cvlservPay);
    pushIf('hifesPay', '企业补充医保', setl.hifesPay);
    pushIf('hifmiPay', '居民大病保险', setl.hifmiPay);
    pushIf('hifobPay', '职工大额补助', setl.hifobPay);
    pushIf('mafPay', '医疗救助', setl.mafPay);
    pushIf('hifdmPay', '伤残人员医疗保障', setl.hifdmPay);
    // 个账 ≠ 现金自付：仅 acct_pay
    pushIf('acctPay', '医保个账', setl.acctPay ?? payment.acctPay);
  } else {
    pushIf('fundPaySumamt', '基金支付合计', payment.fundPaySumamt);
    pushIf('acctPay', '医保个账', payment.acctPay);
  }

  // 个人现金（现金/微信等），不是个账；优先院内摘要 psnCashPay
  const cashAmount = Number(payment.psnCashPay ?? payment.displayAmount ?? 0);
  pushIf('channelCollect', '个人现金', cashAmount);
  return rows;
});

const showPatientPayComposition = computed(() => patientPayCompositionRows.value.length > 0);

/**
 * 已结支付回看报销详情源：摘要字段 + setlinfo 合并（同键以 setlinfo 为准）。
 * 挂 medType/diseName，把 oth_pay 收成慢病等具名，禁止「其他支出」。
 */
const reimbursementDetailSource = computed((): null | Record<string, unknown> => {
  const payment = selectedPayment.value;
  if (!payment?.insuranceSettled) {
    return null;
  }
  const setl = selectedSetlinfo.value;
  return {
    medfeeSumamt: payment.medfeeSumamt,
    fundPaySumamt: payment.fundPaySumamt,
    acctPay: payment.acctPay,
    psnCashPay: payment.psnCashPay ?? payment.displayAmount,
    medType: payment.medType,
    diseName: payment.diseName,
    ...(setl ?? {}),
  };
});

/** 与确认收费一致：有医保已结摘要才出「报销详情」入口 */
const showReimbursementDetailEntry = computed(
  () =>
    Boolean(selectedPayment.value?.insuranceSettled) && reimbursementDetailSource.value != null,
);

/**
 * 解析某支付单的支付方式展示：本弹窗即时覆盖优先，再读接口 payMethodText。
 */
function resolvePayMethodTextForPayment(
  payment: ChargeSettlementInsuranceSummaryDto | null | undefined,
): string {
  const paymentId = String(payment?.paymentId ?? '').trim();
  if (paymentId) {
    const local = String(localPayMethodTextByPaymentId.value[paymentId] ?? '').trim();
    if (local) {
      return local;
    }
  }
  return String(payment?.payMethodText ?? '').trim();
}

/** 当前支付单支付方式文案（收费明细列共用；改渠道后即时刷新） */
const selectedPayMethodText = computed(() => {
  const fromPayment = resolvePayMethodTextForPayment(selectedPayment.value);
  if (fromPayment) {
    return fromPayment;
  }
  const labels = patientPayCompositionRows.value
    .map((row) => String(row.label ?? '').trim())
    .filter((label) => label.length > 0);
  if (labels.length === 0) {
    return '';
  }
  return labels.join('、');
});

const showSetlinfoDetail = computed(() => {
  const setlinfo = selectedSetlinfo.value;
  if (!setlinfo) {
    return false;
  }
  return OUTPATIENT_CHARGE_SETLINFO_FIELD_DEFS.some((def) => {
    const raw = setlinfo[def.key];
    if (raw === undefined || raw === null) {
      return false;
    }
    return String(raw).trim().length > 0;
  });
});

const setlinfoDisplayRows = computed(() => {
  const setlinfo = selectedSetlinfo.value;
  if (!setlinfo) {
    return [];
  }
  // 混收时回执 medfee/个人负担只含医保上传段；展示与摘要/小票对齐用院内合计
  const payment = selectedPayment.value;
  const hospitalMedfee = payment?.medfeeSumamt;
  const hospitalCash = payment?.psnCashPay ?? payment?.displayAmount;
  const rows: { key: string; label: string; kind: 'money' | 'ratio' | 'text'; value: string }[] =
    [];
  for (const def of OUTPATIENT_CHARGE_SETLINFO_FIELD_DEFS) {
    let raw: null | number | string | undefined = setlinfo[def.key];
    if (def.key === 'medfeeSumamt' && hospitalMedfee != null && String(hospitalMedfee).trim() !== '') {
      raw = hospitalMedfee;
    } else if (
      (def.key === 'psnPartAmt' || def.key === 'psnCashPay') &&
      hospitalCash != null &&
      String(hospitalCash).trim() !== ''
    ) {
      raw = hospitalCash;
    }
    if (raw === undefined || raw === null || String(raw).trim() === '') {
      continue;
    }
    // 金额/比例为 0 时仍展示（平台回执常见）
    let display = formatSetlinfoField(raw, def.kind);
    // 公务员标志按字典 0/1 转是/否，便于收银回看
    if (def.key === 'cvlservFlag') {
      display = formatCvlservFlagText(raw);
    }
    if (def.key === 'clrWay') {
      display = formatClrDictText(raw, clrWayPlatformLabel.value, CLR_WAY_LABELS);
    }
    if (def.key === 'clrType') {
      display = formatClrDictText(raw, clrTypePlatformLabel.value, CLR_TYPE_LABELS);
    }
    rows.push({
      key: def.key,
      label: def.label,
      kind: def.kind,
      value: display,
    });
  }
  return rows;
});

/** 明细：优先后端 chargeLines，再回落收银台 items */
const paymentDetailItems = computed((): ChargeSettlementPaymentLineDto[] => {
  const payment = selectedPayment.value;
  if (!payment) {
    return [];
  }
  const chargeItemById = new Map<string, PendingChargeItemRowDto>();
  for (const row of props.chargeItems ?? []) {
    const id = String(row.chargeItemId ?? '').trim();
    if (id) {
      chargeItemById.set(id, row);
    }
  }
  const lines = payment.chargeLines;
  if (lines && lines.length > 0) {
    return lines.map((line) => mergePaymentLineWithCashierItem(line, chargeItemById));
  }
  const ids = payment.chargeItemIds;
  if (!ids || ids.length === 0) {
    return [];
  }
  const idSet = new Set(ids.map((id) => String(id)));
  return (props.chargeItems ?? [])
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
      // 收银台回落：折后应收优先库内 discountAmount，再试算 discountedAmount
      discountAmount: row.discountAmount ?? row.discountedAmount,
    }));
});

/**
 * 支付明细与收银台同行对齐：缺名或名称被回落成单据号时，用列表项目名校正；
 * 折后价缺省时用收银台已结算行的折后应收补齐（兼容旧接口未回传 discountAmount）。
 */
function mergePaymentLineWithCashierItem(
  line: ChargeSettlementPaymentLineDto,
  chargeItemById: Map<string, PendingChargeItemRowDto>,
): ChargeSettlementPaymentLineDto {
  const fromList = chargeItemById.get(String(line.chargeItemId ?? '').trim());
  if (!fromList) {
    return line;
  }
  const lineName = String(line.itemName ?? '').trim();
  const busNo = String(line.busNo ?? fromList.busNo ?? '').trim();
  const listName = String(fromList.itemName ?? '').trim();
  const useListName = !!listName && (!lineName || (busNo.length > 0 && lineName === busNo));
  const listQty = String(fromList.quantityDisplay ?? '').trim();
  const listUnit = String(fromList.quantityUnit ?? '').trim();
  const lineDiscount = line.discountAmount;
  const hasLineDiscount =
    lineDiscount !== null && lineDiscount !== undefined && String(lineDiscount).trim() !== '';
  const listDiscount = fromList.discountAmount ?? fromList.discountedAmount;
  return {
    ...line,
    itemName: useListName ? listName : line.itemName || listName || line.itemName,
    quantityDisplay: listQty || line.quantityDisplay,
    quantityUnit: listUnit || line.quantityUnit,
    discountAmount: hasLineDiscount ? lineDiscount : listDiscount,
  };
}

/** 明细行是否实际打折（折后应收与原价不一致） */
function isPaymentLineDiscounted(row: ChargeSettlementPaymentLineDto) {
  const original = Number(row.totalPrice);
  const discounted = Number(row.discountAmount);
  if (!Number.isFinite(original) || !Number.isFinite(discounted)) {
    return false;
  }
  return Math.abs(original - discounted) > 0.000001;
}

/** 有折扣能力或本批存在打折行时展示「折后价」 */
const showDiscountedPriceColumn = computed(() => {
  if (props.discountFeatureEnabled) {
    return true;
  }
  return paymentDetailItems.value.some((row) => isPaymentLineDiscounted(row));
});

/**
 * 本支付基金合计：优先 setlinfo.fundPaySumamt，再摘要 fundPaySumamt。
 */
const paymentFundPayTotal = computed(() => {
  const payment = selectedPayment.value;
  if (!payment?.insuranceSettled) {
    return 0;
  }
  const fromSetl = Number(payment.setlinfo?.fundPaySumamt ?? NaN);
  if (Number.isFinite(fromSetl) && fromSetl > 0.001) {
    return fromSetl;
  }
  const fromSummary = Number(payment.fundPaySumamt ?? 0);
  if (Number.isFinite(fromSummary) && fromSummary > 0.001) {
    return fromSummary;
  }
  return 0;
});

/** 有基金时才在收费明细露出「报销(估)」列 */
const showLineFundEstimateColumns = computed(() => paymentFundPayTotal.value > 0.001);

/**
 * 支付明细 → 预结算预览行形，供与确认收费同口径的行级基金分摊。
 */
function toEstimatePreviewRows(
  lines: ChargeSettlementPaymentLineDto[],
): PreSettleChargeLinePreviewDto[] {
  return lines.map((line) => {
    const amount = line.totalPrice;
    return {
      chargeItemId: String(line.chargeItemId ?? ''),
      originalAmount: amount,
      lineAmount: amount,
    };
  });
}

/** chargeItemId → 行级基金估算（按金额比例分摊本支付基金；仅参考） */
const lineFundEstimateById = computed(() => {
  const lines = paymentDetailItems.value;
  if (!showLineFundEstimateColumns.value || lines.length === 0) {
    return new Map<string, LineFundPayEstimate>();
  }
  return estimateLineFundPayByProportion(
    toEstimatePreviewRows(lines),
    null,
    paymentFundPayTotal.value,
  );
});

/**
 * 取行估算；无 id 时回落空。
 */
function resolveLineFundEstimate(
  row: ChargeSettlementPaymentLineDto,
): LineFundPayEstimate | undefined {
  const id = String(row.chargeItemId ?? '').trim();
  if (!id) {
    return undefined;
  }
  return lineFundEstimateById.value.get(id);
}

/** 报销金额(估) 展示。 */
function formatEstimatedFundPay(row: ChargeSettlementPaymentLineDto) {
  const estimate = resolveLineFundEstimate(row);
  if (!estimate) {
    return '—';
  }
  return formatMoney(estimate.estimatedFundPay);
}

/** 报销比例(估) 展示：如 35.2%。 */
function formatEstimatedFundRatio(row: ChargeSettlementPaymentLineDto) {
  const estimate = resolveLineFundEstimate(row);
  const ratio = estimate?.estimatedFundRatio;
  if (ratio === null || ratio === undefined || !Number.isFinite(ratio)) {
    return '—';
  }
  return `${(ratio * 100).toFixed(1)}%`;
}

/** 折后价展示：有折后应收用库内值，否则回落原价 */
function resolveDiscountedPrice(row: ChargeSettlementPaymentLineDto) {
  const raw = row.discountAmount;
  if (raw !== null && raw !== undefined && String(raw).trim() !== '') {
    return raw;
  }
  return row.totalPrice;
}

function formatMoney(value: null | number | string | undefined) {
  return formatMoneyDisplay(value);
}

function formatSetlinfoField(
  value: null | number | string | undefined,
  kind: 'money' | 'ratio' | 'text',
) {
  if (value === undefined || value === null || String(value).trim() === '') {
    return '—';
  }
  if (kind === 'text') {
    return String(value).trim();
  }
  const num = Number(value);
  if (!Number.isFinite(num)) {
    return String(value);
  }
  if (kind === 'ratio') {
    return `${(num * 100).toFixed(2)}%`;
  }
  return `¥${formatMoney(num)}`;
}

/** 公务员标志展示：0→否 / 1→是，其余保留原文 */
function formatCvlservFlagText(value: null | number | string | undefined) {
  const text = String(value ?? '').trim();
  if (text === '1') {
    return '是';
  }
  if (text === '0') {
    return '否';
  }
  return text || '—';
}

/**
 * 清算方式（基线字典 clr_way）。
 * 局点有时不补零，1 与 01 都视为按项目。
 */
const CLR_WAY_LABELS: Record<string, string> = {
  '01': '按项目',
  '1': '按项目',
  '02': '单病种',
  '2': '单病种',
  '03': '按床日',
  '3': '按床日',
  '04': '按人头',
  '4': '按人头',
  '05': 'DRGs点数法',
  '5': 'DRGs点数法',
  '99': '其他',
  '9': '其他',
};

/** 清算类别（基线字典 clr_type） */
const CLR_TYPE_LABELS: Record<string, string> = {
  '11': '门诊',
  '21': '住院',
  '41': '药店购药',
  '99': '其他',
};

/** 编码转「名称（编码）」；平台镜像优先，其次基线字典，未识别则保留原码 */
function formatClrDictText(
  value: null | number | string | undefined,
  platformLabel: string,
  fallback: Record<string, string>,
) {
  const code = String(value ?? '').trim();
  if (!code) {
    return '—';
  }
  const padded = /^\d$/.test(code) ? code.padStart(2, '0') : '';
  const label = platformLabel || fallback[code] || (padded ? fallback[padded] : '') || '';
  if (!label || label === code) {
    return code;
  }
  return `${label}（${code}）`;
}

/** 用 1901 本地镜像补基线字典没有的局点编码 */
async function loadClrPlatformLabel(
  dictType: 'clr_type' | 'clr_way',
  code: string,
  target: typeof clrWayPlatformLabel,
  tokenRef: { current: number },
) {
  const token = tokenRef.current + 1;
  tokenRef.current = token;
  target.value = '';
  if (!code) {
    return;
  }
  const dictValues = /^\d$/.test(code) ? [code, code.padStart(2, '0')] : [code];
  try {
    const result = await lookupPlatformDictLabelsApi({ dictType, dictValues });
    if (token !== tokenRef.current) {
      return;
    }
    const labels = result.labelsByValue ?? {};
    const padded = dictValues.length > 1 ? dictValues[1] : '';
    target.value = String(labels[code] ?? (padded ? labels[padded] : '') ?? '').trim();
  } catch {
    if (token !== tokenRef.current) {
      return;
    }
    target.value = '';
  }
}

const clrWayTokenBox = { current: 0 };
const clrTypeTokenBox = { current: 0 };

watch(
  () =>
    [
      visible.value,
      String(selectedSetlinfo.value?.clrWay ?? '').trim(),
      String(selectedSetlinfo.value?.clrType ?? '').trim(),
    ] as const,
  ([open, clrWay, clrType]) => {
    if (!open) {
      return;
    }
    void loadClrPlatformLabel('clr_way', clrWay, clrWayPlatformLabel, clrWayTokenBox);
    void loadClrPlatformLabel('clr_type', clrType, clrTypePlatformLabel, clrTypeTokenBox);
  },
);

/** 列表金额：displayAmount 为 0 时回落医保医疗费总额 */
function resolvePaymentListAmount(row: ChargeSettlementInsuranceSummaryDto) {
  const display = Number(row.displayAmount);
  if (Number.isFinite(display) && display !== 0) {
    return display;
  }
  const medfee = Number(row.medfeeSumamt);
  if (Number.isFinite(medfee) && medfee !== 0) {
    return medfee;
  }
  return display || medfee || 0;
}

function formatBillDate(billDate: null | string | undefined) {
  if (!billDate) {
    return '--';
  }
  return dayjs(billDate).format('YYYY-MM-DD HH:mm');
}

function paymentRowClassName({ row }: { row: ChargeSettlementInsuranceSummaryDto }) {
  return String(row.paymentId ?? '') === dialogSelectedPaymentId.value
    ? 'is-selected-payment-row'
    : '';
}

function applyDialogPayment(paymentId: string) {
  const id = String(paymentId ?? '').trim();
  dialogSelectedPaymentId.value = id;
  selectedPaymentId.value = id;
}

function syncSelectionOnOpen() {
  const options = paymentRows.value;
  const preferred = String(selectedPaymentId.value ?? '').trim();
  if (preferred && options.some((row) => String(row.paymentId ?? '') === preferred)) {
    applyDialogPayment(preferred);
    return;
  }
  applyDialogPayment(String(options[0]?.paymentId ?? ''));
}

watch(visible, (open) => {
  if (open) {
    syncSelectionOnOpen();
  }
});

watch(
  () => props.payments,
  () => {
    if (visible.value) {
      syncSelectionOnOpen();
    }
  },
);

function handlePaymentRowClick(row: ChargeSettlementInsuranceSummaryDto) {
  applyDialogPayment(String(row.paymentId ?? ''));
}

function handleClose() {
  visible.value = false;
}

/** 打开落账后改自付渠道弹窗（须已选中支付单） */
function handleOpenReviseChannel() {
  const id = String(dialogSelectedPaymentId.value ?? '').trim();
  if (!id) {
    return;
  }
  reviseChannelVisible.value = true;
}

/**
 * 改渠道成功：先回填本弹窗「支付方式」列，再通知父级拉最新摘要。
 */
function handleReviseChannelSuccess(payload: { payMethodText: string }) {
  const paymentId = String(dialogSelectedPaymentId.value ?? '').trim();
  const text = String(payload?.payMethodText ?? '').trim();
  if (paymentId && text) {
    localPayMethodTextByPaymentId.value = {
      ...localPayMethodTextByPaymentId.value,
      [paymentId]: text,
    };
  }
  emit('revise-channel-success');
}
</script>

<template>
  <AppDialog v-model="visible" title="支付记录" width="1100px">
    <div class="payment-dialog">
      <section class="payment-dialog__section">
        <SectionTitle title="支付单" />
        <ElTable
          v-if="paymentRows.length > 0"
          class="l2-med-table mt-2 w-full"
          :data="paymentRows"
          border
          stripe
          row-key="paymentId"
          max-height="220"
          :header-cell-style="l2TableHeaderCellStyle"
          :cell-style="l2TableCellStyle"
          :row-class-name="paymentRowClassName"
          @row-click="handlePaymentRowClick"
        >
          <ElTableColumn
            prop="paymentNo"
            label="支付单号"
            min-width="160"
            align="left"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ String(row.paymentNo ?? '').trim() || row.paymentId || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="个人现金实收" width="120" align="right" header-align="center">
            <template #default="{ row }">
              ¥{{ formatMoney(resolvePaymentListAmount(row)) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="cashierName"
            label="收款人"
            width="100"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ String(row.cashierName ?? '').trim() || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="账单时间" width="160" align="center">
            <template #default="{ row }">
              {{ formatBillDate(row.billDate) }}
            </template>
          </ElTableColumn>
        </ElTable>
        <ElEmpty v-else class="py-4" description="暂无支付记录" :image-size="64" />
      </section>

      <section v-if="selectedPayment && showInsuranceSummary" class="payment-dialog__section">
        <div class="payment-dialog__section-head">
          <SectionTitle class="mb-0" title="医保费用摘要" />
          <ElButton
            v-if="showReimbursementDetailEntry"
            link
            type="primary"
            @click="reimbursementDetailVisible = true"
          >
            报销详情
          </ElButton>
        </div>
        <div class="payment-dialog__summary mt-2">
          <div class="payment-dialog__summary-item">
            <span class="payment-dialog__summary-label">医疗费总额</span>
            <span>¥{{ formatMoney(selectedPayment.medfeeSumamt) }}</span>
          </div>
          <div class="payment-dialog__summary-item payment-dialog__summary-item--fund">
            <span class="payment-dialog__summary-label">基金支付合计</span>
            <span>¥{{ formatMoney(selectedPayment.fundPaySumamt) }}</span>
          </div>
          <div class="payment-dialog__summary-item payment-dialog__summary-item--fund">
            <span class="payment-dialog__summary-label">医保个账</span>
            <span>¥{{ formatMoney(selectedPayment.acctPay) }}</span>
          </div>
          <div class="payment-dialog__summary-item payment-dialog__summary-item--cash">
            <span class="payment-dialog__summary-label">个人现金</span>
            <span>¥{{ formatMoney(selectedPayment.psnCashPay) }}</span>
          </div>
        </div>
      </section>

      <section v-if="selectedPayment && showPatientPayComposition" class="payment-dialog__section">
        <div class="payment-dialog__section-head">
          <SectionTitle class="mb-0" title="本次谁付的" />
          <ElButton
            v-if="showReimbursementDetailEntry && !showInsuranceSummary"
            link
            type="primary"
            @click="reimbursementDetailVisible = true"
          >
            报销详情
          </ElButton>
        </div>
        <div class="payment-dialog__summary payment-dialog__summary--compose mt-2">
          <div
            v-for="row in patientPayCompositionRows"
            :key="row.key"
            class="payment-dialog__summary-item"
            :class="{
              'payment-dialog__summary-item--fund':
                row.key !== 'psnCashPay' && row.key !== 'channelCollect',
              'payment-dialog__summary-item--cash':
                row.key === 'psnCashPay' || row.key === 'channelCollect',
            }"
          >
            <span class="payment-dialog__summary-label">{{ row.label }}</span>
            <span>¥{{ formatMoney(row.value) }}</span>
          </div>
        </div>
      </section>

      <section v-if="selectedPayment && showSetlinfoDetail" class="payment-dialog__section">
        <SectionTitle title="医保分摊（国家局 2206）" />
        <ElDescriptions class="payment-dialog__setlinfo mt-2" :column="2" border>
          <ElDescriptionsItem
            v-for="item in setlinfoDisplayRows"
            :key="item.key"
            :label="item.label"
            :span="item.kind === 'text' ? 2 : 1"
          >
            {{ item.value }}
          </ElDescriptionsItem>
        </ElDescriptions>
      </section>

      <section v-if="selectedPayment" class="payment-dialog__section">
        <SectionTitle title="收费明细" />
        <ElTable
          v-if="paymentDetailItems.length > 0"
          class="l2-med-table mt-2 w-full"
          :data="paymentDetailItems"
          border
          stripe
          row-key="chargeItemId"
          max-height="280"
          :header-cell-style="l2TableHeaderCellStyle"
          :cell-style="l2TableCellStyle"
        >
          <ElTableColumn
            prop="busNo"
            label="单据号"
            min-width="120"
            align="left"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.busNo || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="itemName"
            label="收费项目"
            min-width="160"
            align="left"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.itemName || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="数量" width="88" align="center" show-overflow-tooltip>
            <template #default="{ row }">
              {{ [row.quantityDisplay, row.quantityUnit].filter(Boolean).join('') || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            label="支付方式"
            min-width="120"
            align="center"
            show-overflow-tooltip
          >
            <template #default>
              {{ selectedPayMethodText || '--' }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="状态" width="88" align="center">
            <template #default="{ row }">
              <ElTag effect="plain">
                {{ row.statusText || row.statusCode || '--' }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn label="金额" width="100" align="right" header-align="right">
            <template #default="{ row }">
              ¥{{ formatMoney(row.totalPrice) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            v-if="showLineFundEstimateColumns"
            label="报销(估)"
            width="100"
            align="right"
            header-align="right"
          >
            <template #default="{ row }">
              ¥{{ formatEstimatedFundPay(row) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            v-if="showLineFundEstimateColumns"
            label="报销比例(估)"
            width="108"
            align="right"
            header-align="right"
          >
            <template #default="{ row }">
              {{ formatEstimatedFundRatio(row) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            v-if="showDiscountedPriceColumn"
            label="折后价"
            width="100"
            align="right"
            header-align="right"
          >
            <template #default="{ row }">
              ¥{{ formatMoney(resolveDiscountedPrice(row)) }}
            </template>
          </ElTableColumn>
        </ElTable>
        <p
          v-if="showLineFundEstimateColumns && paymentDetailItems.length > 0"
          class="payment-dialog__hint mt-2"
        >
          报销(估)按本支付基金合计分摊到明细（仅参考）；以医保分摊总价为准
        </p>
        <p v-else-if="paymentDetailItems.length === 0" class="payment-dialog__hint mt-2">
          该支付单暂无关联收费明细
        </p>
      </section>
    </div>

    <template #footer>
      <ElButton
        type="primary"
        :disabled="!dialogSelectedPaymentId"
        @click="handleOpenReviseChannel"
      >
        改支付方式
      </ElButton>
      <ElButton @click="handleClose">关闭</ElButton>
    </template>
  </AppDialog>

  <ReviseSelfPayChannelsDialog
    v-model="reviseChannelVisible"
    :payment-id="dialogSelectedPaymentId"
    @success="handleReviseChannelSuccess"
  />

  <!-- 未打开不挂载，避免切换支付单时关窗态白算 -->
  <InsuranceReimbursementDetailDialog
    v-if="reimbursementDetailVisible"
    v-model="reimbursementDetailVisible"
    :source="reimbursementDetailSource"
    :fund-details="selectedPayment?.fundDetails"
  />
</template>

<style scoped>
.payment-dialog {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.payment-dialog__section {
  min-width: 0;
}

.payment-dialog__section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.payment-dialog__summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.payment-dialog__summary--compose {
  grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
}

.payment-dialog__summary-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 12px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.payment-dialog__summary-item--fund {
  color: #2563eb;
}

.payment-dialog__summary-item--cash {
  color: #ea580c;
}

.payment-dialog__summary-label {
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.payment-dialog__hint {
  margin: 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.payment-dialog__setlinfo :deep(.el-descriptions__label) {
  width: 160px;
  color: var(--el-text-color-secondary);
}

.payment-dialog :deep(.el-table .is-selected-payment-row > td.el-table__cell) {
  background-color: var(--el-color-primary-light-9) !important;
}

.payment-dialog :deep(.el-table .el-table__row) {
  cursor: pointer;
}
</style>
