<script setup lang="ts">
/**
 * 门诊/住院结算共用的「报销详情」只读弹窗。
 * 有 setldetail 时并入主列表具名展示（慢病大病/救助等）；无则走 setlinfo + 差额补行。
 */
import type {
  InsuranceReimbursementDetailRow,
  InsuranceReimbursementFundDetailLine,
} from '#/chs/composables/build-insurance-reimbursement-detail-rows';

import { computed } from 'vue';

import { ElButton } from 'element-plus';

import AppDialog from '#/components/app-dialog.vue';
import { buildInsuranceReimbursementDetailRows } from '#/chs/composables/build-insurance-reimbursement-detail-rows';
import { formatMoneyDisplay } from '#/utils/format/money-scale';

defineOptions({ name: 'InsuranceReimbursementDetailDialog' });

const props = withDefaults(
  defineProps<{
    /** 可选 setldetail 基金行（门诊/住院已结） */
    fundDetails?: InsuranceReimbursementFundDetailLine[] | null;
    /** 扁平报销源（预结算 yb* 或 setlinfo） */
    source?: null | Record<string, unknown>;
    title?: string;
  }>(),
  {
    fundDetails: null,
    source: null,
    title: '报销详情',
  },
);

const visible = defineModel<boolean>({ default: false });

/**
 * 仅弹窗打开时组装分项，避免预结算快照变更时在关窗态白算。
 */
const detailRows = computed((): InsuranceReimbursementDetailRow[] => {
  if (!visible.value) {
    return [];
  }
  return buildInsuranceReimbursementDetailRows(
    props.source ?? undefined,
    props.fundDetails,
  );
});

const hasContent = computed(() => detailRows.value.length > 0);

/**
 * 金额行展示为 ¥x.xx；文本行展示 text。
 *
 * @param row 详情行
 */
function formatRowDisplay(row: InsuranceReimbursementDetailRow): string {
  if (row.kind === 'text') {
    return row.text || '—';
  }
  return `¥${formatMoneyDisplay(row.value)}`;
}
</script>

<template>
  <AppDialog v-model="visible" :title="title" width="720px" destroy-on-close>
    <div v-if="hasContent" class="reimburse-detail">
      <div class="reimburse-detail__list">
        <div
          v-for="row in detailRows"
          :key="row.key"
          class="reimburse-detail__row"
        >
          <span class="reimburse-detail__label">{{ row.label }}</span>
          <strong class="reimburse-detail__value">{{ formatRowDisplay(row) }}</strong>
        </div>
      </div>
    </div>
    <p v-else class="reimburse-detail__empty">暂无医保报销分项</p>
    <template #footer>
      <ElButton @click="visible = false">关闭</ElButton>
    </template>
  </AppDialog>
</template>

<style scoped>
.reimburse-detail__list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 24px;
  row-gap: 10px;
}

.reimburse-detail__row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  min-width: 0;
  font-size: 14px;
  font-weight: 600;
  line-height: 22px;
}

.reimburse-detail__label {
  color: var(--el-text-color-primary);
  font-weight: 600;
}

.reimburse-detail__value {
  flex-shrink: 0;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.reimburse-detail__empty {
  margin: 0;
  font-size: 14px;
  color: var(--el-text-color-secondary);
}
</style>
