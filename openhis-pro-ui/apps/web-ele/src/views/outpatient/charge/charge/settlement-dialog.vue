<script setup lang="ts">
import type { TableColumn } from '@zxplat-core/table-layout-ui';

import type {
  OpInsurancePreSettleGroupDto,
  PreSettleChargeLinePreviewDto,
} from '#/api/outpatient-charge/outpatient-charge.types';
import type { RefundChannelDisplayItem } from '#/utils/payment/payment-channel-options';

import { computed, ref, watch } from 'vue';

import { getPaymentTypeTagStyles } from '@zxplat/utils';

import { ElButton, ElInput, ElTag } from 'element-plus';

import { formatDiscountRateDisplay } from '#/api/basic/charge-discount-config';
import InsutypeCashierTag from '#/chs/components/insutype-cashier-tag.vue';
import { formatInsutypeCashierLabel } from '#/chs/constants/reconciliation';
import AppDialog from '#/components/app-dialog.vue';
import L2SchemaElTable from '#/components/l2/l2-schema-el-table.vue';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import SectionTitle from '#/components/layouts/section-title.vue';
import MultiPaymentDetailRows from '#/components/payment/multi-payment-detail-rows.vue';
import { formatMoneyDisplay, scaleMoneySettle, sumMoneyThenCalc } from '#/utils/format/money-scale';
import {
  hasScanPayInCashPaymentRows,
  type CashPaymentDetailRow,
  seedCashPaymentDetailRows,
} from '#/utils/payment/multi-payment-details';
import { resolveCollectPayChannelCode } from '#/utils/payment/payment-channel-options';

import InsuranceReimbursementDetailDialog from '#/chs/components/insurance-reimbursement-detail-dialog.vue';

import {
  estimateLineFundPayByProportion,
  type LineFundPayEstimate,
} from './estimate-line-fund-pay';
import { OUTPATIENT_CHARGE_FEE_DETAIL_FIELD_DEFS } from './outpatient-charge.constants';
import '../charge-settlement-dialog.css';

type PayChannelOption = { label: string; value: string };

interface InsuranceBreakdownItem {
  key: string;
  label: string;
  value: number;
}

defineOptions({
  name: 'ChargeSettlementDialog',
});

const props = withDefaults(
  defineProps<{
    /** 弹窗标题（默认：确认收费） */
    dialogTitle?: string;
    displayAmount?: number | string;
    /** 本批优惠合计（原价−折后） */
    discountAmountTotal?: number | string;
    /** 医保个人账户支付前余额（1101 balc；无医保时不传） */
    insuranceAccountBalance?: null | number | string;
    /**
     * 公务员标志（2206 cvlserv_flag；0/1；仅展示）
     */
    insuranceCvlservFlag?: null | string;
    insuranceBreakdownItems?: InsuranceBreakdownItem[];
    /** 报销详情完整源（预结算 yb* 扁平对象；有值才显示详情按钮） */
    insuranceReimbursementSource?: null | Record<string, unknown>;
    /** 多账户混合结算时的医保分组（仅多 account 时展示） */
    insuranceGroups?: OpInsurancePreSettleGroupDto[];
    loading?: boolean;
    payChannelOptions?: PayChannelOption[];
    previews?: PreSettleChargeLinePreviewDto[];
    /**
     * 第二段明细（半退「待重收」）；有值时与 previews 分表展示，禁止混在一张表。
     */
    secondaryPreviews?: PreSettleChargeLinePreviewDto[];
    /** 第二段表格标题（默认：待重收项目） */
    secondaryProjectTableTitle?: string;
    /** 主操作按钮文案（默认：确认收费） */
    primaryButtonText?: string;
    /** 中部表格卡片标题（默认：收费项目） */
    projectTableTitle?: string;
    /** 小结/底部高亮金额标签（默认：应收金额） */
    receivableAmountLabel?: string;
    /** 是否展示银联被扫区（ZXPlat 模块 + Win native 就绪） */
    scanPayEnabled?: boolean;
    /** 半成功锁定：禁止改付款码/支付方式，仅允许补结算 */
    scanInputLocked?: boolean;
    /** 扫码状态提示（父组件写入） */
    scanStatusText?: string;
    /** 退费原路渠道行（showPayChannel=false 时展示） */
    refundChannelItems?: RefundChannelDisplayItem[];
    selectedChargeCount?: number;
    /** 是否展示支付方式选择（退费原路返回时为 false） */
    showPayChannel?: boolean;
    summaryInsuranceAmount?: number | string;
    /** 金额小结「医保金额」文案（退费半退可改为「待重收」） */
    summaryInsuranceLabel?: string;
    summarySelfPayAmount?: number | string;
    /** 金额小结「自费金额」文案（退费半退可改为「拟退合计」） */
    summarySelfPayLabel?: string;
  }>(),
  {
    dialogTitle: '确认收费',
    displayAmount: 0,
    discountAmountTotal: 0,
    insuranceAccountBalance: undefined,
    insuranceCvlservFlag: undefined,
    insuranceBreakdownItems: () => [],
    insuranceReimbursementSource: null,
    insuranceGroups: () => [],
    loading: false,
    payChannelOptions: () => [],
    previews: () => [],
    secondaryPreviews: () => [],
    secondaryProjectTableTitle: '待重收项目',
    primaryButtonText: '确认收费',
    projectTableTitle: '收费项目',
    receivableAmountLabel: '个人现金（待收）',
    refundChannelItems: () => [],
    scanPayEnabled: false,
    scanInputLocked: false,
    scanStatusText: '',
    selectedChargeCount: 0,
    showPayChannel: true,
    summaryInsuranceAmount: 0,
    summaryInsuranceLabel: '医保金额',
    summarySelfPayAmount: 0,
    summarySelfPayLabel: '自费金额',
  },
);

const emit = defineEmits<{
  confirmCharge: [];
}>();

const visible = defineModel<boolean>({ required: true });
/** 组合收款明细行（合计须等于个人现金应收） */
const paymentDetailRows = defineModel<CashPaymentDetailRow[]>('paymentDetailRows', {
  default: () => [],
});
const scanCode = defineModel<string>('scanCode', { default: '' });

/** 报销详情子弹窗 */
const reimbursementDetailVisible = ref(false);
/**
 * 中部内容页签：费用去向 / 收费项目。
 * 自费无去向时默认项目页签；退费固定项目明细。
 */
const contentTab = ref<'destination' | 'items'>('destination');

/**
 * 有费用分摊即医保预结算成功，露出详情入口。
 * 禁止 Object.keys 扫整份预结算快照。
 */
const showReimbursementDetailEntry = computed(
  () => props.insuranceBreakdownItems.length > 0 && props.insuranceReimbursementSource != null,
);

/** 退费确认（原路返回）：不展示收费侧「报销合计」主视线 */
const isRefundSettle = computed(() => !props.showPayChannel);

/** 半退：有待重收第二段表 */
const isHalfRefundSettle = computed(
  () => isRefundSettle.value && (props.secondaryPreviews?.length ?? 0) > 0,
);

/** 应收 > 0 才需要选支付方式 / 扫付款码（医保全额覆盖等零元场景跳过） */
const needCashPay = computed(() => {
  const amount = Number(props.displayAmount ?? 0);
  return Number.isFinite(amount) && amount > 0.001;
});
const showPayChannelSection = computed(() => props.showPayChannel && needCashPay.value);
const showScanPaySection = computed(
  () =>
    showPayChannelSection.value &&
    props.scanPayEnabled &&
    hasScanPayInCashPaymentRows(paymentDetailRows.value),
);
const zeroPayHint = computed(() => {
  const insurance = Number(props.summaryInsuranceAmount ?? 0);
  return Number.isFinite(insurance) && insurance > 0.001
    ? '医保已全额覆盖，无需个人现金实收'
    : '本单金额为 0，无需支付';
});

/** 应收个人现金数值（明细合计校验展示） */
const receivableCashNum = computed(() => {
  const amount = Number(props.displayAmount ?? 0);
  if (!Number.isFinite(amount)) {
    return 0;
  }
  return Math.max(0, amount);
});

watch(visible, (open) => {
  if (open) {
    // 退费固定看项目；收费医保看费用去向；自费只看项目
    if (isRefundSettle.value) {
      contentTab.value = 'items';
    } else {
      contentTab.value =
        props.insuranceBreakdownItems.length > 0 ? 'destination' : 'items';
    }
  }
  // 半成功补结算时保留状态，勿清空付款码区提示所需上下文
  if (open && !props.scanInputLocked) {
    scanCode.value = '';
    // 退费原路返回（showPayChannel=false）不预填现金实收行，避免误提示「将记为现金实收」
    if (props.showPayChannel && paymentDetailRows.value.length === 0) {
      seedPaymentRowsFromReceivable();
    }
  }
});

/**
 * 打开结算窗时按应收预填一条支付明细（渠道取可见列表默认）。
 */
function seedPaymentRowsFromReceivable() {
  const cash = receivableCashNum.value;
  const defaultCode = resolveCollectPayChannelCode(cash, props.payChannelOptions ?? []);
  paymentDetailRows.value = seedCashPaymentDetailRows(cash, defaultCode);
}

function formatMoney(value: null | number | string | undefined) {
  return formatMoneyDisplay(value);
}

/** 费用性质标签文案：与 IF-OPC-03 待收费列表 feeNatureDisplay 同口径 */
function resolveFeeNatureLabel(row: PreSettleChargeLinePreviewDto) {
  const label = String(row.feeNatureDisplay ?? '').trim();
  if (!label) {
    return '—';
  }
  return label;
}

/** 有职工/居民/离休险种时类型列只显险种，不再叠「国家医保」 */
function hasInsutypeCashierTag(row: PreSettleChargeLinePreviewDto) {
  return Boolean(formatInsutypeCashierLabel(row.insutype));
}

function resolveFeeNatureTagStyle(row: PreSettleChargeLinePreviewDto) {
  const label = resolveFeeNatureLabel(row);
  if (label === '—') {
    return undefined;
  }
  const { bgColor, textColor } = getPaymentTypeTagStyles(label);
  return { backgroundColor: bgColor, color: textColor, border: 'none' };
}

/** 预览行单价：后端原价口径；缺字段时回落行金额以免空列 */
function resolvePreviewUnitPrice(row: PreSettleChargeLinePreviewDto) {
  if (row.unitPrice !== null && row.unitPrice !== undefined && row.unitPrice !== '') {
    return row.unitPrice;
  }
  return row.originalAmount ?? row.lineAmount;
}

/** 预览行原价金额：勿用折后应收冒充「金额」列 */
function resolvePreviewOriginalAmount(row: PreSettleChargeLinePreviewDto) {
  if (row.originalAmount !== null && row.originalAmount !== undefined && row.originalAmount !== '') {
    return row.originalAmount;
  }
  return row.lineAmount;
}

/** 预览行折后价：打折后为折后应收，未打折与原价相同 */
function resolvePreviewDiscountedAmount(row: PreSettleChargeLinePreviewDto) {
  if (row.discountedAmount !== null && row.discountedAmount !== undefined && row.discountedAmount !== '') {
    return row.discountedAmount;
  }
  return row.lineAmount;
}

/** 数量展示：拼接单位，如「1支」 */
function formatQuantityWithUnit(row: PreSettleChargeLinePreviewDto) {
  const display = String(row.quantityDisplay ?? '').trim();
  if (!display) {
    return '—';
  }
  const unit = String(row.quantityUnit ?? '').trim();
  return unit ? `${display}${unit}` : display;
}

/** 弹窗表格分页占位（无服务端分页） */
const insuranceGroupQueryParams = ref({ pageNo: 1, pageSize: 50 });
const previewQueryParams = ref({ pageNo: 1, pageSize: 100 });

const insuranceGroupColumns: TableColumn[] = [
  {
    prop: 'groupIndex',
    label: '组',
    width: 48,
    align: 'center',
    headerAlign: 'center',
    slot: 'groupIndex',
  },
  {
    prop: 'medTypeDisplay',
    label: '医疗类别',
    minWidth: 108,
    align: 'left',
    headerAlign: 'center',
    slot: 'medType',
  },
  {
    prop: 'medfeeSumamt',
    label: '医疗费',
    width: 96,
    align: 'right',
    headerAlign: 'center',
    slot: 'medfee',
  },
  {
    prop: 'fundPaySumamt',
    label: '基金',
    width: 88,
    align: 'right',
    headerAlign: 'center',
    slot: 'fund',
  },
  {
    prop: 'acctPay',
    label: '医保个账',
    width: 88,
    align: 'right',
    headerAlign: 'center',
    slot: 'acct',
  },
  {
    prop: 'psnCashPay',
    label: '个人现金',
    width: 88,
    align: 'right',
    headerAlign: 'center',
    slot: 'cash',
  },
];

const displayAmountNum = computed(() => Number(props.displayAmount ?? 0));

const discountAmountNum = computed(() => Number(props.discountAmountTotal ?? 0));

const showDiscountAmount = computed(
  () => Number.isFinite(discountAmountNum.value) && discountAmountNum.value > 0.000001,
);

/** 主表 + 重收表任一有折率则展示折扣列 */
const showPreviewDiscountColumn = computed(() => {
  const rows = [...props.previews, ...props.secondaryPreviews];
  return rows.some((row) => {
    const rate = Number(row.discountRate ?? 0);
    return Number.isFinite(rate) && rate > 0 && rate <= 1;
  });
});

/** 是否拆分第二段明细表（半退拟退/重收） */
const showSecondaryPreviewTable = computed(() => props.secondaryPreviews.length > 0);

/** 预览行折扣展示 */
function formatPreviewDiscount(row: PreSettleChargeLinePreviewDto) {
  if (row.discountRate === null || row.discountRate === undefined || row.discountRate === '') {
    return '—';
  }
  const display = formatDiscountRateDisplay(row.discountRate);
  return display === '款员定' ? '—' : display;
}

/** 费用分摊「基金支付合计」：作为无分组时的整单分摊池 */
const fundPayTotalForEstimate = computed(() => {
  for (const item of props.insuranceBreakdownItems) {
    if (item.key === 'fundPay') {
      const n = Number(item.value ?? 0);
      return Number.isFinite(n) ? n : 0;
    }
  }
  return 0;
});

/**
 * 主表+重收表行级基金估算（按金额比例；仅参考）。
 */
const lineFundEstimateById = computed(() => {
  const rows = [...props.previews, ...props.secondaryPreviews];
  return estimateLineFundPayByProportion(
    rows,
    props.insuranceGroups,
    fundPayTotalForEstimate.value,
  );
});

/** 有基金可分摊时才露出「报销(估)」列；退费确认不展示报销估算 */
const showLineFundEstimateColumns = computed(() => {
  if (isRefundSettle.value) {
    return false;
  }
  if (fundPayTotalForEstimate.value > 0.001) {
    return true;
  }
  return (props.insuranceGroups ?? []).some((g) => Number(g.fundPaySumamt ?? 0) > 0.001);
});

/** 取行估算；无 id 时回落空 */
function resolveLineFundEstimate(
  row: PreSettleChargeLinePreviewDto,
): LineFundPayEstimate | undefined {
  const id = String(row.chargeItemId ?? '').trim();
  if (!id) {
    return undefined;
  }
  return lineFundEstimateById.value.get(id);
}

/** 报销比例(估) 展示：如 35.2% */
function formatEstimatedFundRatio(row: PreSettleChargeLinePreviewDto) {
  const estimate = resolveLineFundEstimate(row);
  const ratio = estimate?.estimatedFundRatio;
  if (ratio === null || ratio === undefined || !Number.isFinite(ratio)) {
    return '—';
  }
  return `${(ratio * 100).toFixed(1)}%`;
}

/** 报销金额(估) 展示 */
function formatEstimatedFundPay(row: PreSettleChargeLinePreviewDto) {
  const estimate = resolveLineFundEstimate(row);
  if (!estimate) {
    return '—';
  }
  return formatMoney(estimate.estimatedFundPay);
}

const previewColumns = computed<TableColumn[]>(() => {
  const columns: TableColumn[] = [
    {
      type: 'index',
      label: '序号',
      width: 64,
      align: 'center',
      headerAlign: 'center',
    },
    {
      prop: 'itemLabel',
      label: '项目',
      // minWidth 吃掉剩余宽度，避免表尾空一列；略宽于金额列
      minWidth: 220,
      align: 'left',
      headerAlign: 'center',
      slot: 'itemLabel',
      showOverflowTooltip: true,
    },
  ];
  // 退费确认：类别常空，去掉；收费保留类别列
  if (!isRefundSettle.value) {
    columns.push({
      prop: 'category',
      label: '类别',
      width: 72,
      align: 'center',
      headerAlign: 'center',
      slot: 'category',
    });
  }
  columns.push(
    {
      prop: 'unitPrice',
      label: '单价',
      width: 90,
      align: 'right',
      headerAlign: 'center',
      slot: 'unitPrice',
    },
    {
      prop: 'quantityDisplay',
      label: '数量',
      width: 78,
      align: 'center',
      headerAlign: 'center',
      slot: 'quantity',
    },
    {
      prop: 'lineAmount',
      label: '金额',
      width: 90,
      align: 'right',
      headerAlign: 'center',
      slot: 'lineAmount',
    },
  );
  // 医保预结算有基金时：按金额比例估算行级报销（仅参考）
  if (showLineFundEstimateColumns.value) {
    columns.push({
      prop: 'estimatedFundPay',
      label: '报销(估)',
      width: 90,
      align: 'right',
      headerAlign: 'center',
      slot: 'estimatedFundPay',
    });
    columns.push({
      prop: 'estimatedFundRatio',
      label: '报销比例(估)',
      width: 112,
      align: 'right',
      headerAlign: 'center',
      slot: 'estimatedFundRatio',
    });
  }
  // 本批任一行有折扣率时展示折扣列与折后价；金额列仍为原价
  if (showPreviewDiscountColumn.value) {
    columns.push({
      prop: 'discountRate',
      label: '折扣',
      width: 64,
      align: 'center',
      headerAlign: 'center',
      slot: 'discountRate',
    });
    columns.push({
      prop: 'discountedAmount',
      label: '折后价',
      width: 90,
      align: 'right',
      headerAlign: 'center',
      slot: 'discountedAmount',
    });
  }
  columns.push({
    prop: 'feeNatureDisplay',
    label: '类型',
    width: 100,
    align: 'center',
    headerAlign: 'center',
    slot: 'feeNature',
  });
  return columns;
});

/** 原价合计：优先行 originalAmount；金额/抹零时 lineAmount 仍是原价，禁止再「折后+优惠」反推 */
const originalAmountTotal = computed(() =>
  sumMoneyThenCalc(
    props.previews.map((row) => Number(resolvePreviewOriginalAmount(row) ?? 0)),
  ),
);

/**
 * 折后总价：原价合计 − 优惠合计。
 * 折率路径与行折后合计一致；金额/抹零路径行折后价不改，必须靠整单优惠扣减。
 */
const discountedAmountTotal = computed(() => {
  if (!showDiscountAmount.value) {
    return originalAmountTotal.value;
  }
  const afterGap = sumMoneyThenCalc([originalAmountTotal.value, -discountAmountNum.value]);
  if (afterGap < 0) {
    return 0;
  }
  return afterGap;
});

const receivableAmount = computed(() => scaleMoneySettle(displayAmountNum.value));

/**
 * 未报销前总费用：折后合计（无优惠时等于原价合计）。
 * 含医保户与自费户明细，禁止用 ybMedfeeSumamt 冒充（会漏自费段）。
 */
const heroTotalAmount = computed(() => discountedAmountTotal.value);

/** 有医保分摊时标明「未报销前」，避免与待收现金看成同一笔 */
const heroTotalAmountLabel = computed(() => {
  if (props.insuranceBreakdownItems.length > 0 && props.showPayChannel) {
    return '总费用（未报销前）';
  }
  return '总费用';
});

/** 是否医保预结算（有分摊项）；退费也有 breakdown，但不走收费「报销」主视线 */
const isInsuranceSettle = computed(() => props.insuranceBreakdownItems.length > 0);

/** 收费侧才展示「医保报销合计」指标 */
const showChargeInsuranceMetric = computed(
  () => props.showPayChannel && isInsuranceSettle.value,
);

/** 退费应退金额：半退=全退合计；全退=应退总额 */
const refundShouldRefundAmount = computed(() => {
  if (isHalfRefundSettle.value) {
    const n = Number(props.summaryInsuranceAmount ?? 0);
    return Number.isFinite(n) ? n : 0;
  }
  return receivableAmount.value;
});

/** 退费需重收：半退第二行 */
const refundRechargeAmount = computed(() => {
  const n = Number(props.summarySelfPayAmount ?? 0);
  return Number.isFinite(n) ? n : 0;
});

/** 半退且有重收额才亮「需重收」 */
const showRefundRechargeMetric = computed(
  () => isHalfRefundSettle.value && refundRechargeAmount.value > 0.001,
);

/** 退费底部/渠道区金额标签 */
const refundPayAmountLabel = computed(() => props.receivableAmountLabel || '应退金额');

/** 费用明细里的个账（提示文案用） */
const accountPayAmount = computed(() => {
  const item = props.insuranceBreakdownItems.find((row) => row.key === 'accountPay');
  const value = Number(item?.value ?? 0);
  return Number.isFinite(value) ? value : 0;
});

/** 家庭共济分项（含于个账；>0 时账户区明示） */
const mulaidPayAmount = computed(() => {
  const item = props.insuranceBreakdownItems.find((row) => row.key === 'mulaidPay');
  const value = Number(item?.value ?? 0);
  return Number.isFinite(value) ? value : 0;
});

/** 按 key 取分摊金额 */
function resolveBreakdownValue(key: string) {
  const item = props.insuranceBreakdownItems.find((row) => row.key === key);
  const value = Number(item?.value ?? 0);
  return Number.isFinite(value) ? value : 0;
}

/** 基金支付合计（表头） */
const fundPayTotal = computed(() => resolveBreakdownValue('fundPay'));

/**
 * 医保报销合计：基金 + 个账（个账口径已含共济时不再加 mulaid，避免双计）。
 */
const insuranceReimburseTotal = computed(() =>
  sumMoneyThenCalc([fundPayTotal.value, accountPayAmount.value]),
);

/** 费用去向左列：基金分项 keys */
const FUND_COLUMN_KEYS = new Set([
  'poolingPay',
  'cvlservPay',
  'hifesPay',
  'hifmiPay',
  'largeDiseasePay',
  'hifobPay',
  'mafPay',
  'hifdmPay',
  'otherPay',
]);

/** 费用去向右列：个账/共济/减免等 keys */
const ACCOUNT_COLUMN_KEYS = new Set([
  'accountPay',
  'mulaidPay',
  'wltPay',
  'wltAcctMulaidPay',
  'policyDiscount',
  'deductibleLine',
  'selfPayInScope',
  'selfPayOutScope',
]);

/**
 * 从分摊项按 key 集合抽出 label-value 行（常量表顺序；≈0 隐藏，统筹常显）。
 */
function buildBreakdownColumnRows(keys: Set<string>) {
  if (!isInsuranceSettle.value) {
    return [] as { key: string; label: string; value: number }[];
  }
  const valueMap = new Map<string, number>();
  const labelMap = new Map<string, string>();
  for (const item of props.insuranceBreakdownItems) {
    valueMap.set(item.key, item.value);
    if (item.label) {
      labelMap.set(item.key, item.label);
    }
  }
  const rows: { key: string; label: string; value: number }[] = [];
  const usedKeys = new Set<string>();
  for (const def of OUTPATIENT_CHARGE_FEE_DETAIL_FIELD_DEFS) {
    if (!keys.has(def.key) || !valueMap.has(def.key)) {
      continue;
    }
    const value = Number(valueMap.get(def.key) ?? 0);
    const alwaysShow = def.key === 'poolingPay' || def.key === 'accountPay';
    if (!alwaysShow && Math.abs(value) < 0.000001) {
      continue;
    }
    usedKeys.add(def.key);
    rows.push({
      key: def.key,
      label: labelMap.get(def.key) ?? def.label,
      value,
    });
  }
  for (const item of props.insuranceBreakdownItems) {
    if (!keys.has(item.key) || usedKeys.has(item.key)) {
      continue;
    }
    const value = Number(item.value ?? 0);
    if (!Number.isFinite(value) || Math.abs(value) < 0.000001) {
      continue;
    }
    rows.push({
      key: item.key,
      label: item.label || item.key,
      value,
    });
  }
  return rows;
}

/** 费用去向左列：基金分项 */
const fundColumnRows = computed(() => buildBreakdownColumnRows(FUND_COLUMN_KEYS));

/** 费用去向右列：个账与共济等 */
const accountColumnRows = computed(() => buildBreakdownColumnRows(ACCOUNT_COLUMN_KEYS));

/** 右列合计（展示用） */
const accountColumnTotal = computed(() =>
  sumMoneyThenCalc(accountColumnRows.value.map((row) => row.value)),
);

/** 首屏总费用辅文：原价 + 已选项数 */
const metricTotalSub = computed(() => {
  const parts: string[] = [];
  if (showDiscountAmount.value) {
    parts.push(`原价 ${formatMoney(originalAmountTotal.value)}`);
  }
  parts.push(`已选 ${props.selectedChargeCount} 项`);
  return parts.join(' · ');
});

/** 待收辅文（收费）；退费另写 */
const metricCashSub = computed(() => {
  if (isRefundSettle.value) {
    if (isHalfRefundSettle.value) {
      return '净退 = 应退 − 需重收';
    }
    return '原路退回患者';
  }
  if (receivableCashNum.value <= 0.001) {
    return isInsuranceSettle.value ? '医保已全额覆盖' : '无需支付';
  }
  return isInsuranceSettle.value ? '需患者自付补缴' : '需全额自付';
});

/**
 * 「个人现金待收」提示金额：必须与弹窗底部应收 / props.displayAmount 一致。
 * 禁止优先用费用明细里的 cashPay（医保口径 ybPsnCashPay）——挂医保户但未进 medfee 的院内差额
 * 只体现在 displayAmount，若用医保口径会少提示、少扫码（如茶碱 0.75）。
 */
const personalCashPayAmount = computed(() => displayAmountNum.value);
/**
 * 有个人现金应付时展示对照提示（医保个账 ≠ 微信/现金实收）。
 * 退费原路返回（showPayChannel=false）不展示：displayAmount 是应退总额，不是待收现金。
 */
const showPersonalCashHint = computed(
  () =>
    props.showPayChannel &&
    props.insuranceBreakdownItems.length > 0 &&
    personalCashPayAmount.value > 0.001,
);

/** 组合收款实收说明，避免与医保个账混淆 */
const channelCollectHint = computed(() => {
  const codes = (paymentDetailRows.value ?? [])
    .map((row) => String(row.payChannelCode ?? '').trim())
    .filter((code) => code.length > 0);
  if (codes.length === 0) {
    return '（实收渠道与医保个账不是同一笔）';
  }
  if (codes.length > 1) {
    return '（将按多渠道分摊记实收，不是医保个账）';
  }
  const code = codes[0]!;
  if (code === 'SCAN_PAY' || code === 'WECHAT') {
    return '（将记为微信/扫码实收，不是医保个账）';
  }
  if (code === 'ALIPAY') {
    return '（将记为支付宝实收，不是医保个账）';
  }
  if (code === 'CASH') {
    return '（将记为现金实收，不是医保个账）';
  }
  if (code === 'BANK_CARD') {
    return '（将记为银行卡实收，不是医保个账）';
  }
  return '（实收渠道与医保个账不是同一笔）';
});

const personalCashHintText = computed(() => {
  const cashText = formatMoney(personalCashPayAmount.value);
  const channelHint = channelCollectHint.value;
  if (accountPayAmount.value > 0.001) {
    // 有共济时把共济金额写进提示，避免只见「个账」不见来源
    if (mulaidPayAmount.value > 0.001) {
      return `医保个账 ¥${formatMoney(accountPayAmount.value)}（含家庭共济 ¥${formatMoney(mulaidPayAmount.value)}），个人现金待收 ¥${cashText}${channelHint}`;
    }
    return `医保个账 ¥${formatMoney(accountPayAmount.value)}，个人现金待收 ¥${cashText}${channelHint}`;
  }
  return `个人现金待收 ¥${cashText}${channelHint}`;
});

/** 支付前个账余额旁：有共济时补充说明，避免「余额0却扣个账」误判 */
const insuranceMulaidHintText = computed(() => {
  if (mulaidPayAmount.value <= 0.001) {
    return '';
  }
  return `本次个账支出含家庭共济 ¥${formatMoney(mulaidPayAmount.value)}`;
});

/** 多账户混合才出分组表；单组与三桶重复，不占首屏 */
const showInsuranceGroups = computed(() => (props.insuranceGroups?.length ?? 0) > 1);

/** 预览行按 chargeCategoryDisplay 聚合，写入首屏一行 meta */
const previewCategoryBreakdown = computed(() => {
  const bucket = new Map<string, number>();
  // 按类别累加原价，供「西药 ¥x · 检查 ¥y」一行展示
  for (const row of props.previews) {
    const label =
      String(row.chargeCategoryDisplay ?? row.category ?? '').trim() || '其他';
    const piece = Number(resolvePreviewOriginalAmount(row) ?? 0);
    const prev = bucket.get(label) ?? 0;
    bucket.set(label, sumMoneyThenCalc([prev, piece]));
  }
  return [...bucket.entries()]
    .map(([label, amount]) => ({ label, amount }))
    .filter((item) => item.amount > 0.000001)
    .sort((a, b) => b.amount - a.amount);
});

const showInsuranceAccountBalance = computed(() => {
  const value = props.insuranceAccountBalance;
  if (value === undefined || value === null || value === '') {
    return false;
  }
  return Number.isFinite(Number(value));
});

/** 仅公务员（平台 cvlserv_flag=1）才回显公务员待遇 */
const showInsuranceCvlservFlag = computed(() => {
  return String(props.insuranceCvlservFlag ?? '').trim() === '1';
});

/** 账户信息区是否展示（余额或公务员任一有值） */
const showAccountInfoCard = computed(
  () => showInsuranceAccountBalance.value || showInsuranceCvlservFlag.value,
);

const insuranceAccountBalanceDisplay = computed(() => {
  if (!showInsuranceAccountBalance.value) {
    return '—';
  }
  return `¥${formatMoney(props.insuranceAccountBalance)}`;
});

/**
 * 待收为 0 且有医保分摊时：列出实际抵扣渠道，替代大 ¥0.00。
 */
const insuranceCoverSummaryText = computed(() => {
  const parts: string[] = [];
  for (const row of [...fundColumnRows.value, ...accountColumnRows.value]) {
    if (row.value > 0.001) {
      parts.push(`${row.label} ¥${formatMoney(row.value)}`);
    }
  }
  if (parts.length === 0) {
    return '医保已全额覆盖，本笔无需收取现金。';
  }
  return `医保已通过 ${parts.join(' + ')} 完成报销，本笔无需收取现金。`;
});

/** 收费且待收为 0、有医保：展示浅绿说明条 */
const showInsuranceCoverCard = computed(
  () => props.showPayChannel && !needCashPay.value && isInsuranceSettle.value,
);

/**
 * 顶部「个人现金」展示：有待收显示金额；医保全覆盖显示「无需现金」。
 */
const chargeCashMetricText = computed(() => {
  if (receivableCashNum.value > 0.001) {
    return `¥${formatMoney(receivableAmount.value)}`;
  }
  if (isInsuranceSettle.value) {
    return '无需现金';
  }
  return '¥0.00';
});

/** 顶部待收着色：有值警示红；全覆盖绿色；其余主文字色 */
const chargeCashMetricClass = computed(() => {
  if (receivableCashNum.value > 0.001) {
    return 'is-due';
  }
  if (isInsuranceSettle.value) {
    return 'is-ok';
  }
  return '';
});

/** 底栏待收文案（收费）；全覆盖不写大零 */
const chargeFooterCashText = computed(() => {
  if (receivableCashNum.value > 0.001) {
    return `¥${formatMoney(receivableAmount.value)}`;
  }
  if (isInsuranceSettle.value) {
    return '无需现金';
  }
  return `¥${formatMoney(receivableAmount.value)}`;
});

/** 关闭确认收费弹窗 */
const handleCancel = () => {
  visible.value = false;
};
</script>

<template>
  <AppDialog
    v-model="visible"
    class="charge-settlement-dialog"
    :title="props.dialogTitle"
    width="1080px"
  >
    <div class="charge-settle-dialog-body">
      <!-- 顶部指标：收费=总费用/报销/待收；退费=应退/需重收/净退 -->
      <div class="charge-settle-sec charge-settle-sec--block">
        <h3 class="charge-settle-sec__title">
          {{ isRefundSettle ? '退费摘要' : '结算摘要' }}
        </h3>
      </div>
      <div
        v-if="isRefundSettle"
        class="charge-settle-metrics is-refund"
        :class="{
          'is-self-pay': !showRefundRechargeMetric && !isHalfRefundSettle,
        }"
      >
        <div class="charge-settle-metric">
          <span class="charge-settle-metric__lab">应退</span>
          <strong class="charge-settle-metric__val">
            ¥{{ formatMoney(refundShouldRefundAmount) }}
          </strong>
          <span class="charge-settle-metric__sub">{{ metricTotalSub }}</span>
        </div>
        <div v-if="showRefundRechargeMetric" class="charge-settle-metric">
          <span class="charge-settle-metric__lab">需重收</span>
          <strong class="charge-settle-metric__val">
            ¥{{ formatMoney(refundRechargeAmount) }}
          </strong>
          <span class="charge-settle-metric__sub">保留项再结算</span>
        </div>
        <div v-if="isHalfRefundSettle" class="charge-settle-metric">
          <span class="charge-settle-metric__lab">{{ props.receivableAmountLabel }}</span>
          <strong
            class="charge-settle-metric__val"
            :class="{ 'is-due': receivableCashNum > 0.001 }"
          >
            ¥{{ formatMoney(receivableAmount) }}
          </strong>
          <span class="charge-settle-metric__sub">{{ metricCashSub }}</span>
        </div>
      </div>
      <div
        v-else
        class="charge-settle-metrics"
        :class="{ 'is-self-pay': !showChargeInsuranceMetric }"
      >
        <div class="charge-settle-metric">
          <span class="charge-settle-metric__lab">{{ heroTotalAmountLabel }}</span>
          <strong class="charge-settle-metric__val">
            ¥{{ formatMoney(heroTotalAmount) }}
          </strong>
          <span class="charge-settle-metric__sub">{{ metricTotalSub }}</span>
        </div>
        <div v-if="showChargeInsuranceMetric" class="charge-settle-metric">
          <span class="charge-settle-metric__lab">医保报销合计</span>
          <strong class="charge-settle-metric__val is-ins">
            ¥{{ formatMoney(insuranceReimburseTotal) }}
          </strong>
          <span class="charge-settle-metric__sub">基金支付 + 医保个账 + 共济</span>
        </div>
        <div class="charge-settle-metric">
          <span class="charge-settle-metric__lab">{{ props.receivableAmountLabel }}</span>
          <strong class="charge-settle-metric__val" :class="chargeCashMetricClass">
            {{ chargeCashMetricText }}
          </strong>
          <span class="charge-settle-metric__sub">{{ metricCashSub }}</span>
        </div>
      </div>
      <p v-if="showPersonalCashHint" class="charge-settle-cash-hint">
        {{ personalCashHintText }}
      </p>

      <!-- 页签：收费医保有去向；退费暂不展示费用摘要，只看项目 -->
      <div v-if="!isRefundSettle" class="charge-settle-tabs">
        <button
          v-if="showChargeInsuranceMetric"
          type="button"
          class="charge-settle-tab"
          :class="{ 'is-active': contentTab === 'destination' }"
          @click="contentTab = 'destination'"
        >
          费用去向与明细
        </button>
        <button
          type="button"
          class="charge-settle-tab"
          :class="{ 'is-active': contentTab === 'items' }"
          @click="contentTab = 'items'"
        >
          收费项目明细
        </button>
      </div>

      <div class="charge-settle-body">
        <!-- 收费：费用去向 -->
        <div
          v-show="showChargeInsuranceMetric && contentTab === 'destination'"
          class="charge-settle-pane"
        >
          <template v-if="previewCategoryBreakdown.length > 0">
            <div class="charge-settle-sec">
              <h3 class="charge-settle-sec__title">费用分项</h3>
            </div>
            <div class="charge-settle-chips">
              <span
                v-for="item in previewCategoryBreakdown"
                :key="item.label"
                class="charge-settle-chip"
              >
                {{ item.label }} ¥{{ formatMoney(item.amount) }}
              </span>
            </div>
          </template>
          <div class="charge-settle-sec">
            <h3 class="charge-settle-sec__title">报销详情去向</h3>
            <div class="charge-settle-sec__right">
              总计抵扣
              <strong>¥{{ formatMoney(insuranceReimburseTotal) }}</strong>
              <ElButton
                v-if="showReimbursementDetailEntry"
                link
                type="primary"
                @click="reimbursementDetailVisible = true"
              >
                报销详情
              </ElButton>
            </div>
          </div>
          <div class="charge-settle-dest">
            <div class="charge-settle-cols">
              <div>
                <div class="charge-settle-col-title">
                  <span>基金支付</span>
                  <span>¥{{ formatMoney(fundPayTotal) }}</span>
                </div>
                <div
                  v-for="item in fundColumnRows"
                  :key="item.key"
                  class="charge-settle-lv"
                >
                  <span>{{ item.label }}</span>
                  <strong>¥{{ formatMoney(item.value) }}</strong>
                </div>
              </div>
              <div>
                <div class="charge-settle-col-title">
                  <span>个人账户与共济</span>
                  <span>¥{{ formatMoney(accountColumnTotal) }}</span>
                </div>
                <div
                  v-for="item in accountColumnRows"
                  :key="item.key"
                  class="charge-settle-lv"
                  :class="{ 'is-neg': item.value < -0.000001 }"
                >
                  <span>{{ item.label }}</span>
                  <strong>¥{{ formatMoney(item.value) }}</strong>
                </div>
              </div>
            </div>
            <div
              v-if="showAccountInfoCard || insuranceMulaidHintText"
              class="charge-settle-dest__foot"
            >
              <span v-if="showInsuranceAccountBalance">
                个账余额（支付前） {{ insuranceAccountBalanceDisplay }}
              </span>
              <span v-if="showInsuranceCvlservFlag">公务员待遇：是</span>
              <span v-if="insuranceMulaidHintText">{{ insuranceMulaidHintText }}</span>
            </div>
          </div>
          <div v-if="showInsuranceGroups" class="charge-settle-groups">
            <SectionTitle class="mb-2" title="医保分组（多账户混合）" />
            <L2ListShell :show-pagination="false">
              <L2SchemaElTable
                :data="props.insuranceGroups"
                :columns="insuranceGroupColumns"
                row-key="groupIndex"
              >
                <template #groupIndex="{ row }">{{ row.groupIndex ?? '—' }}</template>
                <template #medType="{ row }">
                  {{ row.medTypeDisplay || row.medType || '—' }}
                </template>
                <template #medfee="{ row }">¥{{ formatMoney(row.medfeeSumamt) }}</template>
                <template #fund="{ row }">¥{{ formatMoney(row.fundPaySumamt) }}</template>
                <template #acct="{ row }">
                  <span>¥{{ formatMoney(row.acctPay) }}</span>
                  <span
                    v-if="Number(row.acctMulaidPay ?? 0) > 0.001"
                    class="copy-group-mulaid"
                  >
                    （含共济 ¥{{ formatMoney(row.acctMulaidPay) }}）
                  </span>
                </template>
                <template #cash="{ row }">¥{{ formatMoney(row.psnCashPay) }}</template>
              </L2SchemaElTable>
            </L2ListShell>
          </div>
        </div>

        <!-- 收费/退费项目（单行平铺列）；退费固定展示 -->
        <div v-show="isRefundSettle || contentTab === 'items'" class="charge-settle-pane">
          <div class="charge-settle-sec">
            <h3 class="charge-settle-sec__title">
              已选{{ props.projectTableTitle }}（{{ previews.length }}）
            </h3>
            <div class="charge-settle-sec__right">
              原价合计 ¥{{ formatMoney(originalAmountTotal) }}
              <template v-if="showDiscountAmount">
                / 折后 ¥{{ formatMoney(discountedAmountTotal) }}
              </template>
            </div>
          </div>
          <p v-if="showLineFundEstimateColumns" class="charge-settle-fund-estimate-hint">
            报销(估)按医保明细分割权重分摊基金，仅供参考；以费用去向总价为准
          </p>
          <div class="copy-table-card">
            <L2ListShell :show-pagination="false">
              <L2SchemaElTable
                :data="previews"
                :columns="previewColumns"
                :max-height="previews.length > 9 ? 320 : undefined"
                row-key="chargeItemId"
              >
                <template #itemLabel="{ row }">{{ row.itemLabel || '—' }}</template>
                <template #category="{ row }">{{ row.chargeCategoryDisplay || '—' }}</template>
                <template #unitPrice="{ row }">
                  ¥{{ formatMoney(resolvePreviewUnitPrice(row)) }}
                </template>
                <template #quantity="{ row }">{{ formatQuantityWithUnit(row) }}</template>
                <template #lineAmount="{ row }">
                  ¥{{ formatMoney(resolvePreviewOriginalAmount(row)) }}
                </template>
                <template #estimatedFundPay="{ row }">
                  ¥{{ formatEstimatedFundPay(row) }}
                </template>
                <template #estimatedFundRatio="{ row }">
                  {{ formatEstimatedFundRatio(row) }}
                </template>
                <template #discountedAmount="{ row }">
                  ¥{{ formatMoney(resolvePreviewDiscountedAmount(row)) }}
                </template>
                <template #discountRate="{ row }">{{ formatPreviewDiscount(row) }}</template>
                <template #feeNature="{ row }">
                  <span class="charge-settle-nature">
                    <InsutypeCashierTag
                      v-if="hasInsutypeCashierTag(row)"
                      :insutype="row.insutype"
                    />
                    <ElTag
                      v-else-if="resolveFeeNatureLabel(row) !== '—'"
                      :style="resolveFeeNatureTagStyle(row)"
                    >
                      {{ resolveFeeNatureLabel(row) }}
                    </ElTag>
                    <span v-else>—</span>
                  </span>
                </template>
              </L2SchemaElTable>
            </L2ListShell>
          </div>
          <div v-if="showSecondaryPreviewTable" class="charge-settle-secondary">
            <SectionTitle class="mb-2" :title="props.secondaryProjectTableTitle" />
            <L2ListShell :show-pagination="false">
              <L2SchemaElTable
                :data="secondaryPreviews"
                :columns="previewColumns"
                :max-height="secondaryPreviews.length > 9 ? 280 : undefined"
                row-key="chargeItemId"
              >
                <template #itemLabel="{ row }">{{ row.itemLabel || '—' }}</template>
                <template #category="{ row }">{{ row.chargeCategoryDisplay || '—' }}</template>
                <template #unitPrice="{ row }">
                  ¥{{ formatMoney(resolvePreviewUnitPrice(row)) }}
                </template>
                <template #quantity="{ row }">{{ formatQuantityWithUnit(row) }}</template>
                <template #lineAmount="{ row }">
                  ¥{{ formatMoney(resolvePreviewOriginalAmount(row)) }}
                </template>
                <template #estimatedFundPay="{ row }">
                  ¥{{ formatEstimatedFundPay(row) }}
                </template>
                <template #estimatedFundRatio="{ row }">
                  {{ formatEstimatedFundRatio(row) }}
                </template>
                <template #discountedAmount="{ row }">
                  ¥{{ formatMoney(resolvePreviewDiscountedAmount(row)) }}
                </template>
                <template #discountRate="{ row }">{{ formatPreviewDiscount(row) }}</template>
                <template #feeNature="{ row }">
                  <span class="charge-settle-nature">
                    <InsutypeCashierTag
                      v-if="hasInsutypeCashierTag(row)"
                      :insutype="row.insutype"
                    />
                    <ElTag
                      v-else-if="resolveFeeNatureLabel(row) !== '—'"
                      :style="resolveFeeNatureTagStyle(row)"
                    >
                      {{ resolveFeeNatureLabel(row) }}
                    </ElTag>
                    <span v-else>—</span>
                  </span>
                </template>
              </L2SchemaElTable>
            </L2ListShell>
          </div>
        </div>
      </div>

      <!-- 支付 / 退费 / 扫码；全覆盖时改说明条，不下大零 -->
      <div class="charge-settle-sec charge-settle-sec--block">
        <h3 class="charge-settle-sec__title">
          {{ isRefundSettle ? '退款方式' : '收款方式' }}
        </h3>
      </div>
      <div v-if="showInsuranceCoverCard" class="charge-settle-cover">
        <p class="charge-settle-cover__title">无需个人现金实收</p>
        <p class="charge-settle-cover__body">{{ insuranceCoverSummaryText }}</p>
      </div>
      <div v-else class="charge-settle-pay">
        <div class="charge-settle-pay__top">
          <span>{{ isRefundSettle ? refundPayAmountLabel : '待收金额' }}</span>
          <strong>¥{{ formatMoney(receivableAmount) }}</strong>
        </div>
        <template v-if="showPayChannelSection">
          <MultiPaymentDetailRows
            v-model="paymentDetailRows"
            :pay-channel-options="payChannelOptions"
            :receivable-amount="receivableCashNum"
            :disabled="props.scanInputLocked || props.loading"
          />
        </template>
        <p v-else-if="props.showPayChannel" class="copy-refund-hint">{{ zeroPayHint }}</p>
        <div v-else class="copy-refund-confirm">
          <div class="copy-refund-confirm__channels">
            <div class="copy-refund-confirm__channels-title">退费渠道（原路返回）</div>
            <template v-if="props.refundChannelItems.length > 0">
              <div
                v-for="(item, idx) in props.refundChannelItems"
                :key="`${item.label}-${idx}`"
                class="copy-refund-confirm__channel-row"
              >
                <span>{{ item.label }}</span>
                <strong v-if="item.amount != null">¥{{ formatMoney(item.amount) }}</strong>
                <strong v-else>原路返回</strong>
              </div>
            </template>
            <p v-else class="copy-refund-hint">按原支付渠道原路返回，无需选择支付方式。</p>
          </div>
        </div>
        <div v-if="showScanPaySection" class="charge-settle-scan">
          <div class="copy-discount-row">
            <span>付款码</span>
            <ElInput
              v-model="scanCode"
              class="copy-input-number"
              :placeholder="
                props.scanInputLocked
                  ? '银联已扣款，请直接确认收费补结算'
                  : '请扫码或输入付款码（仅扫码行金额）'
              "
              :disabled="props.scanInputLocked"
              :clearable="!props.scanInputLocked"
              @keyup.enter="emit('confirmCharge')"
            />
          </div>
          <p v-if="props.scanInputLocked" class="copy-scan-status">
            银联已扣款成功：请点「确认收费」补结算，勿重复扫码
          </p>
          <p v-else-if="props.scanStatusText" class="copy-scan-status">
            {{ props.scanStatusText }}
          </p>
        </div>
      </div>

      <div class="charge-settle-footer">
        <div class="charge-settle-footer__amount">
          <span>{{ isRefundSettle ? refundPayAmountLabel : '待收金额' }}</span>
          <strong>
            {{ isRefundSettle ? `¥${formatMoney(receivableAmount)}` : chargeFooterCashText }}
          </strong>
        </div>
        <div class="flex gap-2">
          <ElButton @click="handleCancel">取消</ElButton>
          <ElButton type="primary" :loading="loading" @click="emit('confirmCharge')">
            {{ props.primaryButtonText }}
          </ElButton>
        </div>
      </div>
    </div>
  </AppDialog>

  <InsuranceReimbursementDetailDialog
    v-if="reimbursementDetailVisible"
    v-model="reimbursementDetailVisible"
    :source="props.insuranceReimbursementSource"
  />
</template>

<style scoped>
.copy-table-card {
  overflow-x: auto;
}

.copy-discount-row {
  display: grid;
  grid-template-columns: 60px minmax(0, 1fr);
  align-items: center;
  gap: 8px;
  color: var(--el-text-color-primary);
  font-size: 14px;
  line-height: 22px;
}

.copy-input-number {
  width: 100%;
}

.copy-scan-status {
  margin: 8px 0 0;
  color: var(--el-color-warning);
  font-size: 14px;
  line-height: 22px;
}

.copy-refund-hint {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 14px;
  line-height: 22px;
}

.copy-refund-confirm__channels {
  border-radius: 4px;
  background: var(--el-fill-color-light);
  padding: 10px 12px;
}

.copy-refund-confirm__channels-title {
  margin-bottom: 8px;
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
  line-height: 22px;
}

.copy-refund-confirm__channel-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 4px 0;
  color: var(--el-text-color-primary);
  font-size: 14px;
}

.copy-refund-confirm__channel-row strong {
  font-weight: 600;
}

.charge-settle-nature {
  display: inline-flex;
  flex-wrap: nowrap;
  align-items: center;
  justify-content: center;
  gap: 4px;
  white-space: nowrap;
}
</style>

<style>
.charge-settlement-dialog.el-dialog {
  overflow: hidden;
}

.charge-settlement-dialog .el-dialog__body {
  max-width: 100%;
  overflow-x: hidden;
}
</style>
