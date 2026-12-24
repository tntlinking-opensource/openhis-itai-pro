<script setup lang="ts">
import type { CashPaymentDetailRow } from '#/utils/payment/multi-payment-details';
import type { PayChannelOption } from '#/utils/payment/payment-channel-options';

import { computed } from 'vue';

import { ElButton, ElInputNumber, ElOption, ElSelect } from 'element-plus';

import { isScanPayChannel } from '#/composables/payment/useUnionPayScanPay';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import {
  FALLBACK_DEFAULT_PAY_CHANNEL,
  resolveDefaultPayChannelCode,
} from '#/utils/payment/payment-channel-options';
import {
  resolveExclusiveScanPayRowAmount,
  sumCashPaymentDetailRows,
} from '#/utils/payment/multi-payment-details';

defineOptions({
  name: 'MultiPaymentDetailRows',
});

const props = withDefaults(
  defineProps<{
    /** 禁用编辑（半成功锁定等） */
    disabled?: boolean;
    /**
     * 落账后改渠道：允许换渠道，金额只读（禁止增删行）。
     * 与收银确认窗组合收款同布局，仅关掉金额与增删。
     */
    amountReadonly?: boolean;
    /** 是否允许添加/删除行；改渠道场景为 false */
    allowAddRemove?: boolean;
    /** 可选支付渠道 */
    payChannelOptions?: PayChannelOption[];
    /** 应收个人现金；传入时展示「合计 vs 应收」提示 */
    receivableAmount?: null | number;
    /** 是否展示底部合计 */
    showTotal?: boolean;
  }>(),
  {
    disabled: false,
    amountReadonly: false,
    allowAddRemove: true,
    payChannelOptions: () => [],
    receivableAmount: undefined,
    showTotal: true,
  },
);

const rows = defineModel<CashPaymentDetailRow[]>({ required: true });

/** 明细合计（正数行） */
const totalAmount = computed(() => sumCashPaymentDetailRows(rows.value));

/** 含扫码渠道时展示扫码约束提示 */
const hasScanPay = computed(() =>
  rows.value.some((row) => isScanPayChannel(row.payChannelCode)),
);

/** 扫码行金额是否唯一合法 */
const exclusiveScanOk = computed(
  () => resolveExclusiveScanPayRowAmount(rows.value) != null || !hasScanPay.value,
);

/** 与应收差额提示 */
const receivableHint = computed(() => {
  if (props.receivableAmount == null || !Number.isFinite(props.receivableAmount)) {
    return '';
  }
  const expected = Math.max(0, Number(props.receivableAmount));
  if (expected <= 0.001) {
    return '';
  }
  const diff = Number((totalAmount.value - expected).toFixed(2));
  if (Math.abs(diff) <= 0.001) {
    return '';
  }
  if (diff > 0) {
    return `合计超出应收 ¥${diff.toFixed(2)}`;
  }
  return `合计不足应收 ¥${Math.abs(diff).toFixed(2)}`;
});

/**
 * 新增一条支付渠道明细行。
 */
function addPaymentDetailRow() {
  const defaultCode = resolveDefaultPayChannelCode(
    props.payChannelOptions ?? [],
    FALLBACK_DEFAULT_PAY_CHANNEL,
    FALLBACK_DEFAULT_PAY_CHANNEL,
  );
  rows.value.push({
    payChannelCode: defaultCode,
    amount: 0,
  });
}

/**
 * 删除一条支付渠道明细行（至少保留一行）。
 *
 * @param index 行下标
 */
function removePaymentDetailRow(index: number) {
  // 至少保留一行，避免提交时空明细
  if (rows.value.length <= 1) {
    return;
  }
  rows.value.splice(index, 1);
}
</script>

<template>
  <div class="multi-pay-rows">
    <div
      v-for="(row, index) in rows"
      :key="`multi-pay-row-${index}`"
      class="multi-pay-rows__row"
    >
      <ElSelect
        v-model="row.payChannelCode"
        class="multi-pay-rows__channel"
        filterable
        :disabled="disabled"
      >
        <ElOption
          v-for="item in payChannelOptions"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </ElSelect>
      <ElInputNumber
        v-model="row.amount"
        class="multi-pay-rows__amount"
        :precision="2"
        :step="10"
        :min="0"
        controls-position="right"
        :disabled="disabled || amountReadonly"
      />
      <ElButton
        v-if="allowAddRemove"
        link
        type="danger"
        :disabled="disabled || rows.length <= 1"
        @click="removePaymentDetailRow(index)"
      >
        删除
      </ElButton>
    </div>
    <div v-if="allowAddRemove || showTotal" class="multi-pay-rows__footer">
      <ElButton
        v-if="allowAddRemove"
        link
        type="primary"
        :disabled="disabled"
        @click="addPaymentDetailRow"
      >
        添加支付方式
      </ElButton>
      <span v-if="showTotal" class="multi-pay-rows__total">
        合计 ¥{{ formatMoneyDisplay(totalAmount) }}
        <template v-if="receivableAmount != null && Number(receivableAmount) > 0.001">
          / 应收 ¥{{ formatMoneyDisplay(receivableAmount) }}
        </template>
      </span>
    </div>
    <p
      v-if="receivableHint"
      class="multi-pay-rows__hint multi-pay-rows__hint--warn"
    >
      {{ receivableHint }}
    </p>
    <p
      v-if="hasScanPay && !exclusiveScanOk"
      class="multi-pay-rows__hint multi-pay-rows__hint--warn"
    >
      扫码支付每次仅支持一条明细，且金额须大于 0
    </p>
  </div>
</template>

<style scoped>
.multi-pay-rows {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
}

.multi-pay-rows__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.multi-pay-rows__channel {
  width: 140px;
  min-width: 120px;
}

.multi-pay-rows__amount {
  width: 140px;
}

.multi-pay-rows__footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.multi-pay-rows__total {
  font-size: 13px;
  line-height: 20px;
  color: var(--el-text-color-regular);
}

.multi-pay-rows__hint {
  margin: 0;
  font-size: 13px;
  line-height: 20px;
}

.multi-pay-rows__hint--warn {
  color: var(--el-color-warning);
}
</style>
