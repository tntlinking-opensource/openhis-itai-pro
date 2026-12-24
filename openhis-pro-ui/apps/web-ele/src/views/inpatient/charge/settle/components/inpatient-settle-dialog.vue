<script setup lang="ts">
import type { TableColumn } from '@zxplat-core/table-layout-ui';

import type {
  InpatientPreSettleLineEstimateDto,
  InpatientSettleChargeLineDto,
} from '#/api/inpatient-settle';
import type { CashPaymentDetailRow } from '#/utils/payment/multi-payment-details';
import type { PayChannelOption } from '#/utils/payment/payment-channel-options';

import { computed, ref, watch } from 'vue';

import {
  ElButton,
  ElDescriptions,
  ElDescriptionsItem,
  ElInput,
  ElTag,
} from 'element-plus';

import InsuranceReimbursementDetailDialog from '#/chs/components/insurance-reimbursement-detail-dialog.vue';
import AppDialog from '#/components/app-dialog.vue';
import L2SchemaElTable from '#/components/l2/l2-schema-el-table.vue';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import MultiPaymentDetailRows from '#/components/payment/multi-payment-detail-rows.vue';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import {
  hasScanPayInCashPaymentRows,
  seedCashPaymentDetailRows,
} from '#/utils/payment/multi-payment-details';
import { resolveCollectPayChannelCode } from '#/utils/payment/payment-channel-options';

interface InsuranceBreakdownItem {
  key: string;
  label: string;
  value: number | string;
}

defineOptions({
  name: 'InpatientSettleDialog',
});

const props = withDefaults(
  defineProps<{
    chargeLines?: InpatientSettleChargeLineDto[];
    confirmLoading?: boolean;
    /** 渠道实付 C */
    displayAmount?: number | string;
    insuranceBreakdownItems?: InsuranceBreakdownItem[];
    /** 报销详情完整源（预结算 yb*）；有值才显示详情入口 */
    insuranceReimbursementSource?: null | Record<string, unknown>;
    insurancePreSettled?: boolean;
    /** 预结算行级基金报销估算（按 chargeItemId 合并到费用明细） */
    lineEstimates?: InpatientPreSettleLineEstimateDto[];
    loading?: boolean;
    payChannelOptions?: PayChannelOption[];
    /** 库内预交金余额 D */
    prepayNetBalance?: number | string;
    /** 本次预交金冲抵额 O */
    prepayOffsetAmount?: number | string;
    /** 是否全额退预交金 */
    prepayFullRefund?: boolean;
    /** 应退预交金金额 */
    prepayRefundAmount?: number | string;
    previewText?: string;
    receivableTotal?: number | string;
    scanPayEnabled?: boolean;
    scanStatusText?: string;
    settleModeLabel?: string;
  }>(),
  {
    chargeLines: () => [],
    confirmLoading: false,
    displayAmount: 0,
    insuranceBreakdownItems: () => [],
    insuranceReimbursementSource: null,
    insurancePreSettled: false,
    lineEstimates: () => [],
    loading: false,
    payChannelOptions: () => [],
    prepayNetBalance: undefined,
    prepayOffsetAmount: undefined,
    prepayFullRefund: false,
    prepayRefundAmount: undefined,
    previewText: '',
    receivableTotal: 0,
    scanPayEnabled: false,
    scanStatusText: '',
    settleModeLabel: '',
  },
);

const emit = defineEmits<{
  confirm: [];
}>();

const visible = defineModel<boolean>({ required: true });
/** 组合收款明细行（合计须等于渠道实付 C） */
const paymentDetailRows = defineModel<CashPaymentDetailRow[]>('paymentDetailRows', {
  default: () => [],
});
const scanCode = defineModel<string>('scanCode', { default: '' });

/** 报销详情子弹窗 */
const reimbursementDetailVisible = ref(false);

/**
 * 医保预结算成功才露出详情入口；禁止 Object.keys 扫快照。
 */
const showReimbursementDetailEntry = computed(
  () => Boolean(props.insurancePreSettled) && props.insuranceReimbursementSource != null,
);

/** 弹窗表格分页占位 */
const chargeLineQueryParams = ref({ pageNo: 1, pageSize: 100 });

/** chargeItemId → 行级基金估算 */
const lineEstimateById = computed(() => {
  const map = new Map<string, InpatientPreSettleLineEstimateDto>();
  for (const row of props.lineEstimates ?? []) {
    const id = String(row.chargeItemId ?? '').trim();
    if (id) {
      map.set(id, row);
    }
  }
  return map;
});

/**
 * 有任一估算金额时露出「报销(估)」列（基金为 0 也展示，避免列闪烁）。
 */
const showLineFundEstimateColumns = computed(() => {
  if (!props.insurancePreSettled) {
    return false;
  }
  return (props.lineEstimates ?? []).length > 0;
});

const chargeLineColumns = computed<TableColumn[]>(() => {
  const columns: TableColumn[] = [
    {
      prop: 'itemName',
      label: '项目',
      minWidth: 180,
      align: 'left',
      headerAlign: 'center',
      showOverflowTooltip: true,
      slot: 'itemName',
    },
    {
      prop: 'categoryDisplay',
      label: '类别',
      minWidth: 100,
      align: 'left',
      headerAlign: 'center',
      showOverflowTooltip: true,
    },
    {
      prop: 'lineAmount',
      label: '金额',
      width: 110,
      align: 'right',
      headerAlign: 'center',
      slot: 'lineAmount',
    },
  ];
  // 医保预结算有行估算：按 2301 权重分摊的基金（仅参考）
  if (showLineFundEstimateColumns.value) {
    columns.push({
      prop: 'estimatedFundPay',
      label: '报销(估)',
      width: 100,
      align: 'right',
      headerAlign: 'center',
      slot: 'estimatedFundPay',
    });
    columns.push({
      prop: 'estimatedFundRatio',
      label: '报销比例(估)',
      width: 108,
      align: 'right',
      headerAlign: 'center',
      slot: 'estimatedFundRatio',
    });
  }
  return columns;
});

/** 金额两位小数展示。 */
function formatMoney(value: null | number | string | undefined) {
  const n = Number(value ?? 0);
  return Number.isFinite(n) ? formatMoneyDisplay(n) : '0.00';
}

/**
 * 取行估算；无 id 时回落空。
 */
function resolveLineEstimate(
  row: InpatientSettleChargeLineDto,
): InpatientPreSettleLineEstimateDto | undefined {
  const id = String(row.chargeItemId ?? '').trim();
  if (!id) {
    return undefined;
  }
  return lineEstimateById.value.get(id);
}

/** 报销金额(估) 展示。 */
function formatEstimatedFundPay(row: InpatientSettleChargeLineDto) {
  const estimate = resolveLineEstimate(row);
  if (!estimate) {
    return '—';
  }
  if (estimate.estimatedFundPay === null || estimate.estimatedFundPay === undefined) {
    return '—';
  }
  return formatMoney(estimate.estimatedFundPay);
}

/** 报销比例(估) 展示：如 35.2%。 */
function formatEstimatedFundRatio(row: InpatientSettleChargeLineDto) {
  const estimate = resolveLineEstimate(row);
  const ratio = Number(estimate?.estimatedFundRatio ?? NaN);
  if (!Number.isFinite(ratio)) {
    return '—';
  }
  return `${(ratio * 100).toFixed(1)}%`;
}

/** 渠道实付 C（确认录入须等于本值）。 */
const payableDisplay = computed(() => {
  if (props.displayAmount != null && props.displayAmount !== '') {
    return formatMoney(props.displayAmount);
  }
  return formatMoney(0);
});

const showPrepayStrip = computed(() => {
  if (props.prepayNetBalance == null || props.prepayNetBalance === '') {
    return false;
  }
  return Number.isFinite(Number(props.prepayNetBalance));
});

/** 预结算说明：后端 previewText 原样展示（已含 R1～R7）。 */
const formattedPreviewText = computed(() => props.previewText?.trim() ?? '');

/** 应退预交金展示。 */
const prepayRefundDisplay = computed(() => {
  if (props.prepayRefundAmount == null || props.prepayRefundAmount === '') {
    return '';
  }
  const n = Number(props.prepayRefundAmount);
  if (!Number.isFinite(n) || n <= 0) {
    return '';
  }
  const label = props.prepayFullRefund ? '全额退现金' : '退现金';
  return `${label} ¥${formatMoney(n)}`;
});

const payableAmountNum = computed(() => {
  if (props.displayAmount != null && props.displayAmount !== '') {
    return Number(props.displayAmount);
  }
  return 0;
});

const showCashPaySection = computed(() => payableAmountNum.value > 0.001);

const showScanPaySection = computed(
  () =>
    props.scanPayEnabled &&
    hasScanPayInCashPaymentRows(paymentDetailRows.value) &&
    payableAmountNum.value > 0,
);

watch(visible, (open) => {
  // 打开时若父组件未预填，则按渠道实付 C 预填一条（保留页脚默认渠道偏好）
  if (open && paymentDetailRows.value.length === 0) {
    seedPaymentRowsFromPayable();
  }
});

/**
 * 按渠道实付 C 预填一条支付明细。
 */
function seedPaymentRowsFromPayable() {
  const cash = Number.isFinite(payableAmountNum.value)
    ? Math.max(0, payableAmountNum.value)
    : 0;
  const defaultCode = resolveCollectPayChannelCode(cash, props.payChannelOptions ?? []);
  paymentDetailRows.value = seedCashPaymentDetailRows(cash, defaultCode);
}

/** 关闭确认结算弹窗。 */
function handleCancel() {
  visible.value = false;
}
</script>

<template>
  <AppDialog v-model="visible" title="确认住院结算" width="900px" destroy-on-close>
    <div class="settle-dialog-body">
      <div v-if="settleModeLabel" class="settle-dialog-tags">
        <ElTag type="warning" effect="plain">{{ settleModeLabel }}</ElTag>
        <ElTag v-if="insurancePreSettled" type="success" effect="plain">医保预结算</ElTag>
      </div>
      <p
        v-if="formattedPreviewText"
        class="settle-dialog-preview text-sm text-[var(--el-text-color-regular)]"
      >
        {{ formattedPreviewText }}
      </p>
      <div class="settle-dialog-amount">
        <span class="text-[var(--el-text-color-regular)]">应付个人现金</span>
        <strong class="text-[var(--el-color-primary)]">¥{{ payableDisplay }}</strong>
        <span v-if="insurancePreSettled" class="text-xs text-[var(--el-text-color-secondary)]">
          费用合计 ¥{{ formatMoney(receivableTotal) }}
        </span>
      </div>
      <p
        v-if="showPrepayStrip"
        class="settle-dialog-prepay text-sm text-[var(--el-text-color-regular)]"
      >
        预交金余额 ¥{{ formatMoney(prepayNetBalance) }}
        <template v-if="prepayOffsetAmount != null && Number(prepayOffsetAmount) > 0">
          · 本次冲抵 ¥{{ formatMoney(prepayOffsetAmount) }}
        </template>
        <template v-if="prepayRefundDisplay"> · {{ prepayRefundDisplay }}</template>
        <span class="text-xs text-[var(--el-text-color-secondary)]">
          （冲抵后渠道实付；有余退现金）
        </span>
      </p>
      <div v-if="insuranceBreakdownItems.length > 0" class="settle-dialog-section">
        <div class="settle-dialog-section__title settle-dialog-section__title--with-action">
          <span>医保分项</span>
          <ElButton
            v-if="showReimbursementDetailEntry"
            link
            type="primary"
            @click="reimbursementDetailVisible = true"
          >
            报销详情
          </ElButton>
        </div>
        <ElDescriptions :column="2" border>
          <ElDescriptionsItem
            v-for="item in insuranceBreakdownItems"
            :key="item.key"
            :label="item.label"
          >
            ¥{{ formatMoney(item.value) }}
          </ElDescriptionsItem>
        </ElDescriptions>
      </div>
      <div class="settle-dialog-section">
        <div class="settle-dialog-section__title">支付方式</div>
        <MultiPaymentDetailRows
          v-if="showCashPaySection"
          v-model="paymentDetailRows"
          :pay-channel-options="payChannelOptions"
          :receivable-amount="payableAmountNum"
          :disabled="confirmLoading || loading"
        />
        <p v-else class="settle-dialog-zero-hint">
          渠道实付为 0，无需额外支付（预交金已冲抵或医保全额覆盖）
        </p>
      </div>
      <div v-if="showScanPaySection" class="settle-dialog-section">
        <div class="settle-dialog-section__title">银联扫码支付</div>
        <ElInput
          v-model="scanCode"
          placeholder="请扫码或输入付款码（仅扫码行金额）"
          clearable
          @keyup.enter="emit('confirm')"
        />
        <p v-if="scanStatusText" class="settle-dialog-scan-status">{{ scanStatusText }}</p>
      </div>
      <div class="settle-dialog-section">
        <div class="settle-dialog-section__title">结算费用（{{ chargeLines.length }} 项）</div>
        <L2ListShell :show-pagination="false">
          <L2SchemaElTable
            :data="chargeLines"
            :columns="chargeLineColumns"
            :max-height="280"
            row-key="chargeItemId"
          >
            <template #itemName="{ row }">
              <span class="inline-flex items-center gap-1">
                <ElTag v-if="row.offsetChargeLine" type="danger" effect="plain">
                  冲销
                </ElTag>
                <span>{{ row.itemName || '—' }}</span>
              </span>
            </template>
            <template #lineAmount="{ row }">
              <span
                :class="row.offsetChargeLine ? 'text-[var(--el-color-danger)]' : undefined"
              >
                ¥{{ formatMoney(row.lineAmount) }}
              </span>
            </template>
            <template #estimatedFundPay="{ row }">
              ¥{{ formatEstimatedFundPay(row) }}
            </template>
            <template #estimatedFundRatio="{ row }">
              {{ formatEstimatedFundRatio(row) }}
            </template>
          </L2SchemaElTable>
        </L2ListShell>
      </div>
    </div>
    <template #footer>
      <ElButton @click="handleCancel">取消</ElButton>
      <ElButton type="primary" :loading="confirmLoading || loading" @click="emit('confirm')">
        确认结算
      </ElButton>
    </template>
  </AppDialog>

  <!-- 未打开不挂载，避免关窗态跟随快照重算 -->
  <InsuranceReimbursementDetailDialog
    v-if="reimbursementDetailVisible"
    v-model="reimbursementDetailVisible"
    :source="props.insuranceReimbursementSource"
  />
</template>

<style scoped>
.settle-dialog-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.settle-dialog-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.settle-dialog-preview {
  margin: 0;
}

.settle-dialog-amount {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px 12px;
  font-size: 14px;
}

.settle-dialog-amount strong {
  font-size: 22px;
  font-weight: 700;
}

.settle-dialog-prepay {
  margin: 0;
  line-height: 1.5;
}

.settle-dialog-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.settle-dialog-section__title {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.settle-dialog-section__title--with-action {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.settle-dialog-zero-hint {
  margin: 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.settle-dialog-scan-status {
  margin: 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
