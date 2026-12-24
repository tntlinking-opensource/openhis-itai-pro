<script setup lang="ts">
import type { OrderBillingTableRow } from '../../inpatient-billing/services/map-nurse-station-inpatient-billing';

defineOptions({
  name: 'SurgeryOrderPricingExpand',
});

const props = withDefaults(
  defineProps<{
    canCancel?: boolean;
    children?: OrderBillingTableRow[];
  }>(),
  {
    canCancel: false,
    children: () => [],
  },
);

const emit = defineEmits<{
  cancel: [row: OrderBillingTableRow];
}>();

const EXPAND_CHILD_SCROLL_THRESHOLD = 8;

function shouldScroll(childCount = 0) {
  return childCount > EXPAND_CHILD_SCROLL_THRESHOLD;
}

function canCancelChild(child: OrderBillingTableRow) {
  return Boolean(props.canCancel && child.canCancel);
}

/** 数量：×1支，空则 — */
function resolveQtyText(child: OrderBillingTableRow) {
  const qty = String(child.dosage ?? '').trim();
  if (!qty || qty === '—') {
    return '—';
  }
  return qty.startsWith('×') ? qty : `×${qty.replace(/\s+/g, '')}`;
}

/** 单价前加「单价」 */
function resolveUnitPriceText(child: OrderBillingTableRow) {
  const price = String(child.unitPriceText ?? '').trim();
  if (!price || price === '—') {
    return '—';
  }
  return price.startsWith('单价') ? price : `单价${price}`;
}

/** 总价前加「共」 */
function resolveTotalText(child: OrderBillingTableRow) {
  const total = String(child.totalPriceText ?? '').trim();
  if (!total || total === '—') {
    return '—';
  }
  return total.startsWith('共') ? total : `共${total}`;
}

function resolveOperatorTime(child: OrderBillingTableRow) {
  const operator = String(child.requesterName ?? '').trim() || '—';
  const time = String(child.startStopAt ?? '').trim() || '—';
  return `${operator} · ${time}`;
}
</script>

<template>
  <div v-if="children.length > 0" class="surgery-pricing-expand">
    <div
      class="surgery-pricing-expand__list"
      :class="{ 'surgery-pricing-expand__list--scroll': shouldScroll(children.length) }"
    >
      <div v-for="child in children" :key="child.id" class="surgery-pricing-expand__row">
        <span class="surgery-pricing-expand__mark" aria-hidden="true">划</span>
        <span class="surgery-pricing-expand__item" :title="child.content">
          {{ child.content || '—' }}
        </span>
        <span class="surgery-pricing-expand__qty">{{ resolveQtyText(child) }}</span>
        <span class="surgery-pricing-expand__price">
          {{ resolveUnitPriceText(child) }}
        </span>
        <span class="surgery-pricing-expand__total">{{ resolveTotalText(child) }}</span>
        <span class="surgery-pricing-expand__gap" aria-hidden="true" />
        <span class="surgery-pricing-expand__meta">{{ resolveOperatorTime(child) }}</span>
        <span class="surgery-pricing-expand__time-spacer" aria-hidden="true" />
        <span class="surgery-pricing-expand__action">
          <ElButton
            v-if="canCancelChild(child)"
            link
            type="danger"
            @click="emit('cancel', child)"
          >
            冲销
          </ElButton>
          <span v-else class="surgery-pricing-expand__action-empty">—</span>
        </span>
      </div>
    </div>
  </div>
  <div v-else class="surgery-pricing-expand surgery-pricing-expand--empty">
    点击「划价」添加
  </div>
</template>

<style scoped>
.surgery-pricing-expand {
  margin: 0;
  min-width: 0;
  width: 100%;
}

.surgery-pricing-expand--empty {
  color: var(--el-text-color-placeholder);
  font-size: 12px;
  line-height: 1.5;
  padding: 2px 0 2px 26px;
}

.surgery-pricing-expand__list {
  display: flex;
  flex-direction: column;
}

.surgery-pricing-expand__list--scroll {
  max-height: 220px;
  overflow: auto;
}

/**
 * 与主表列对齐（展开区已左缩进状态+类型）：
 * 划+项目(定宽，数量单价总价靠左) | 数量 | 单价 | 总价 | 弹性空白 | 划价人·时间(开立/停嘱250居中) | 占位(执行178) | 冲销(128)
 */
.surgery-pricing-expand__row {
  align-items: center;
  display: grid;
  gap: 0;
  grid-template-columns: 22px 200px 48px 96px 86px minmax(12px, 1fr) 250px 178px 128px;
  min-height: 30px;
  padding: 4px 0;
}

.surgery-pricing-expand__row + .surgery-pricing-expand__row {
  border-top: 1px solid var(--el-border-color-extra-light);
}

.surgery-pricing-expand__mark {
  align-items: center;
  background: var(--el-color-primary-light-8);
  border-radius: 3px;
  color: var(--el-color-primary);
  display: inline-flex;
  font-size: 12px;
  font-weight: 700;
  height: 20px;
  justify-content: center;
  line-height: 1;
  width: 20px;
}

.surgery-pricing-expand__item {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 500;
  min-width: 0;
  overflow: hidden;
  padding-right: 6px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.surgery-pricing-expand__qty,
.surgery-pricing-expand__price,
.surgery-pricing-expand__total {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  padding-right: 4px;
  text-align: left;
  white-space: nowrap;
}

.surgery-pricing-expand__qty {
  font-weight: 700;
}

.surgery-pricing-expand__meta {
  box-sizing: border-box;
  color: var(--el-text-color-primary);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  overflow: hidden;
  padding: 0 8px;
  text-align: center;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.surgery-pricing-expand__gap,
.surgery-pricing-expand__time-spacer {
  display: block;
  min-width: 0;
}

.surgery-pricing-expand__action {
  box-sizing: border-box;
  padding: 0 8px;
  text-align: center;
}

.surgery-pricing-expand__action-empty {
  color: var(--el-text-color-placeholder);
  font-size: 12px;
}
</style>
