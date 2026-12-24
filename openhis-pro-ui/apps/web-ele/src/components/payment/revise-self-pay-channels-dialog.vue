<script setup lang="ts">
/**
 * 落账后改自付支付方式：复用组合收款行布局（MultiPaymentDetailRows），
 * 仅允许换渠道码，金额只读、禁止增删笔数。
 */
import type { OptionDto } from '#/api/outpatient-registration';
import type { CashPaymentDetailRow } from '#/utils/payment/multi-payment-details';
import type { PayChannelOption } from '#/utils/payment/payment-channel-options';

import { computed, ref, watch } from 'vue';

import { ElButton, ElMessage } from 'element-plus';

import {
  httpListRevisableSelfPayChannels,
  httpReviseSelfPayChannelCodes,
} from '#/api/payment/payment-channel-revise.http';
import AppDialog from '#/components/app-dialog.vue';
import MultiPaymentDetailRows from '#/components/payment/multi-payment-detail-rows.vue';
import {
  FALLBACK_PAY_CHANNEL_OPTIONS,
  optionDtosToPayChannelOptions,
  resolvePayChannelDisplayLabel,
} from '#/utils/payment/payment-channel-options';

defineOptions({
  name: 'ReviseSelfPayChannelsDialog',
});

const visible = defineModel<boolean>({ required: true });

const props = withDefaults(
  defineProps<{
    /** 支付主单主键（字符串） */
    paymentId?: string;
  }>(),
  {
    paymentId: '',
  },
);

const emit = defineEmits<{
  /**
   * 改渠道成功：回传新支付方式展示文案，供支付记录「支付方式」列即时刷新。
   */
  success: [payload: { payMethodText: string }];
}>();

const loading = ref(false);
const submitting = ref(false);
const reviseEnabled = ref(false);
const blockedReason = ref('');
/** 与组合收款行同构；下标与 detailIds 对齐 */
const editRows = ref<CashPaymentDetailRow[]>([]);
/** 可改明细主键（与 editRows 一一对应） */
const detailIds = ref<string[]>([]);
const payChannelOptions = ref<PayChannelOption[]>([...FALLBACK_PAY_CHANNEL_OPTIONS]);

const resolvedPaymentId = computed(() => String(props.paymentId ?? '').trim());

const canSubmit = computed(() => {
  if (!reviseEnabled.value || submitting.value || loading.value) {
    return false;
  }
  if (editRows.value.length === 0 || editRows.value.length !== detailIds.value.length) {
    return false;
  }
  return editRows.value.every((row) => Boolean(String(row.payChannelCode ?? '').trim()));
});

/**
 * 打开时按 paymentId 拉取可改行，映射为组合收款行结构。
 */
async function loadRevisableRows() {
  const paymentId = resolvedPaymentId.value;
  if (!paymentId) {
    editRows.value = [];
    detailIds.value = [];
    reviseEnabled.value = false;
    blockedReason.value = '未指定支付单';
    return;
  }
  loading.value = true;
  try {
    const resp = await httpListRevisableSelfPayChannels({ paymentId });
    reviseEnabled.value = resp.reviseEnabled === true;
    blockedReason.value = String(resp.reviseBlockedReason ?? '').trim();
    const optionDtos: OptionDto[] = (resp.payChannelOptions ?? [])
      .filter((opt) => Boolean(opt?.value && opt?.label))
      .map((opt) => ({
        value: String(opt.value),
        label: String(opt.label),
      }));
    payChannelOptions.value = optionDtosToPayChannelOptions(optionDtos).filter(
      (opt) => opt.value !== 'SCAN_PAY',
    );
    const nextRows: CashPaymentDetailRow[] = [];
    const nextIds: string[] = [];
    for (const row of resp.rows ?? []) {
      const id = String(row.detailId ?? '').trim();
      if (!id) {
        continue;
      }
      nextIds.push(id);
      nextRows.push({
        payChannelCode: String(row.payChannelCode ?? '').trim(),
        amount: Number(row.amount ?? 0),
      });
    }
    detailIds.value = nextIds;
    editRows.value = nextRows;
  } catch (error) {
    editRows.value = [];
    detailIds.value = [];
    reviseEnabled.value = false;
    const message = error instanceof Error ? error.message : '加载可改支付方式失败';
    blockedReason.value = message;
    ElMessage.error(message);
  } finally {
    loading.value = false;
  }
}

watch(
  () => [visible.value, resolvedPaymentId.value] as const,
  ([open]) => {
    if (!open) {
      return;
    }
    void loadRevisableRows();
  },
);

/**
 * 按当前编辑行拼支付方式展示文案（与后端 payMethodText 同口径：顿号拼接）。
 */
function buildPayMethodTextFromEditRows(): string {
  const labels: string[] = [];
  const seen = new Set<string>();
  for (const row of editRows.value) {
    const code = String(row.payChannelCode ?? '').trim();
    if (!code || seen.has(code)) {
      continue;
    }
    seen.add(code);
    const label = resolvePayChannelDisplayLabel(code, payChannelOptions.value);
    if (label) {
      labels.push(label);
    }
  }
  return labels.join('、');
}

/**
 * 提交改渠道：请求行与当前可改行一一对应（不改金额、不增删）。
 */
async function handleSubmit() {
  const paymentId = resolvedPaymentId.value;
  if (!paymentId || !canSubmit.value) {
    return;
  }
  submitting.value = true;
  try {
    const items = detailIds.value.map((detailId, index) => ({
      detailId,
      payChannelCode: String(editRows.value[index]?.payChannelCode ?? '').trim(),
    }));
    await httpReviseSelfPayChannelCodes({ paymentId, items });
    const payMethodText = buildPayMethodTextFromEditRows();
    ElMessage.success('支付方式已更新');
    visible.value = false;
    emit('success', { payMethodText });
  } catch (error) {
    const message = error instanceof Error ? error.message : '改支付方式失败';
    ElMessage.error(message);
  } finally {
    submitting.value = false;
  }
}

function handleClose() {
  visible.value = false;
}
</script>

<template>
  <AppDialog v-model="visible" title="改支付方式" width="520px">
    <div v-loading="loading" class="revise-pay-dialog">
      <p v-if="blockedReason && !reviseEnabled" class="revise-pay-dialog__hint">
        {{ blockedReason }}
      </p>
      <p v-else class="revise-pay-dialog__hint">
        仅更换支付渠道，金额与笔数不变；医保/冲抵/银联回执行不可改。
      </p>

      <div v-if="editRows.length > 0" class="revise-pay-dialog__section">
        <div class="revise-pay-dialog__section-title">支付方式</div>
        <MultiPaymentDetailRows
          v-model="editRows"
          :pay-channel-options="payChannelOptions"
          :disabled="!reviseEnabled || submitting"
          amount-readonly
          :allow-add-remove="false"
          :show-total="true"
        />
      </div>
      <p v-else-if="!loading" class="revise-pay-dialog__empty">无可改自付渠道行</p>
    </div>

    <template #footer>
      <ElButton @click="handleClose">取消</ElButton>
      <ElButton type="primary" :disabled="!canSubmit" :loading="submitting" @click="handleSubmit">
        确定
      </ElButton>
    </template>
  </AppDialog>
</template>

<style scoped>
.revise-pay-dialog {
  min-height: 80px;
}

.revise-pay-dialog__hint {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.revise-pay-dialog__section-title {
  margin-bottom: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.revise-pay-dialog__empty {
  margin: 16px 0;
  text-align: center;
  color: var(--el-text-color-placeholder);
}
</style>
