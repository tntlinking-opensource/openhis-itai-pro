<!--
  调价单明细行展开：
  - 药品/耗材：按「药房 × 批号」分列数量与盈亏；多行时末行「小计」；单据底部合计仍为全量。
  - 诊疗：无 location，一对一仅展示调前售价与售价盈亏（单行无小计）。
-->
<script setup lang="ts">
import type { PriceAdjustmentDetailRow, PriceAdjustmentLineRow } from '../types';

import { computed } from 'vue';

import { formatMoneyDisplay, formatPurchaseMoneyDisplay } from '#/utils/format/money-scale';

import { isLogisticsItemTable } from '../utils/price-adjustment-item-table';

defineOptions({ name: 'PriceAdjustmentLineLotExpand' });

interface Props {
  row?: PriceAdjustmentLineRow;
}

/** 本项目展开区数量/盈亏小计（多行时展示） */
interface LineDetailSubtotal {
  quantity: number;
  purchaseImpact: number;
  sellingImpact: number;
}

const props = withDefaults(defineProps<Props>(), {
  row: () => ({}),
});

/**
 * 是否物流口径（药/耗）：展示药房列与进价列。
 * 诊疗恒为 false，无 location。
 */
const isLogistics = computed(() => {
  const style = props.row?.adjustmentStyle;
  if (style === 'logistics') return true;
  if (style === 'clinical') return false;
  return isLogisticsItemTable(props.row?.itemTable);
});

const detailRows = computed<PriceAdjustmentDetailRow[]>(() => props.row?.details ?? []);

/**
 * 本项目子表是否超过一行：仅多行时展示「小计」，单行不必。
 */
const showSubtotal = computed(() => detailRows.value.length > 1);

/**
 * 汇总本项目展开行的数量与盈亏（供小计行；单价列不汇总）。
 */
const subtotal = computed<LineDetailSubtotal>(() => {
  let quantity = 0;
  let purchaseImpact = 0;
  let sellingImpact = 0;
  for (const detail of detailRows.value) {
    const qty = Number(detail.quantity);
    // 可解析数量累加
    if (Number.isFinite(qty)) {
      quantity += qty;
    }
    const purchase = Number(detail.purchaseImpact);
    // 可解析进价盈亏累加
    if (Number.isFinite(purchase)) {
      purchaseImpact += purchase;
    }
    const selling = Number(detail.sellingImpact);
    // 可解析售价盈亏累加
    if (Number.isFinite(selling)) {
      sellingImpact += selling;
    }
  }
  return { quantity, purchaseImpact, sellingImpact };
});

/**
 * 售价金额展示；空值占位「—」。
 *
 * @param value 金额
 */
function formatAmount(value: unknown): string {
  if (value === undefined || value === null || value === '') return '—';
  const n = Number(value);
  if (!Number.isFinite(n)) return '—';
  return formatMoneyDisplay(n);
}

/**
 * 进价单价/进价盈亏展示（最多三位去尾零）。
 *
 * @param value 金额
 */
function formatPurchaseAmount(value: unknown): string {
  if (value === undefined || value === null || value === '') return '—';
  const n = Number(value);
  if (!Number.isFinite(n)) return '—';
  return formatPurchaseMoneyDisplay(n) || '—';
}

/**
 * 数量展示。
 *
 * @param value 数量
 */
function formatQuantity(value: unknown): string {
  if (value === undefined || value === null || value === '') return '—';
  const n = Number(value);
  if (!Number.isFinite(n)) return '—';
  return String(n);
}

/**
 * 药房展示（仅物流行调用）：名称优先，否则库位主键，都无则「未分库」。
 *
 * @param detail 库房+批号明细
 */
function formatLocation(detail: PriceAdjustmentDetailRow): string {
  const name = String(detail.locationName ?? '').trim();
  if (name) return name;
  const id = String(detail.locationId ?? '').trim();
  if (id) return `库位 ${id}`;
  return '未分库';
}
</script>

<template>
  <div class="lot-expand">
    <div v-if="detailRows.length === 0" class="lot-expand__empty">
      {{ isLogistics ? '暂无批号明细' : '暂无调前价明细' }}
    </div>
    <table v-else class="lot-expand__table">
      <thead>
        <tr>
          <th v-if="isLogistics" class="col-loc">药房</th>
          <th v-if="isLogistics" class="col-lot">批号</th>
          <th v-if="isLogistics" class="col-qty">数量</th>
          <th v-if="isLogistics" class="col-amount">调前进价</th>
          <th class="col-amount">调前售价</th>
          <th v-if="isLogistics" class="col-impact">进价盈亏</th>
          <th class="col-impact">售价盈亏</th>
        </tr>
      </thead>
      <tbody>
        <tr
          v-for="(detail, index) in detailRows"
          :key="`${detail.locationId ?? ''}-${detail.lotNumber ?? ''}-${detail.id ?? index}`"
        >
          <td v-if="isLogistics" class="col-loc">{{ formatLocation(detail) }}</td>
          <td v-if="isLogistics" class="col-lot">{{ detail.lotNumber || '—' }}</td>
          <td v-if="isLogistics" class="col-qty tabular-nums">{{ formatQuantity(detail.quantity) }}</td>
          <td v-if="isLogistics" class="col-amount tabular-nums">
            {{ formatPurchaseAmount(detail.oldPurchaseAmount) }}
          </td>
          <td class="col-amount tabular-nums">{{ formatAmount(detail.oldSellingAmount) }}</td>
          <td v-if="isLogistics" class="col-impact tabular-nums">
            {{ formatPurchaseAmount(detail.purchaseImpact) }}
          </td>
          <td class="col-impact tabular-nums">{{ formatAmount(detail.sellingImpact) }}</td>
        </tr>
        <!-- 本项目多药房/多批号时追加小计；单行不展示 -->
        <tr v-if="showSubtotal" class="lot-expand__subtotal">
          <td v-if="isLogistics" class="col-loc">小计</td>
          <td v-if="isLogistics" class="col-lot">—</td>
          <td v-if="isLogistics" class="col-qty tabular-nums">
            {{ formatQuantity(subtotal.quantity) }}
          </td>
          <td v-if="isLogistics" class="col-amount tabular-nums">—</td>
          <td class="col-amount tabular-nums">—</td>
          <td v-if="isLogistics" class="col-impact tabular-nums">
            {{ formatPurchaseAmount(subtotal.purchaseImpact) }}
          </td>
          <td class="col-impact tabular-nums">
            {{ formatAmount(subtotal.sellingImpact) }}
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped lang="scss">
.lot-expand {
  padding: 8px 16px 10px 72px;
  background: var(--el-fill-color-blank);
  border-top: 1px solid var(--el-border-color-lighter);
}

.lot-expand__empty {
  font-size: 13px;
  line-height: 20px;
  color: var(--el-text-color-secondary);
}

.lot-expand__table {
  width: 100%;
  font-size: 13px;
  line-height: 20px;
  border-collapse: collapse;
  table-layout: fixed;

  th,
  td {
    padding: 6px 10px;
    border-bottom: 1px solid var(--el-border-color-lighter);
  }

  th {
    font-weight: 500;
    color: var(--el-text-color-secondary);
    text-align: left;
  }
}

.lot-expand__subtotal {
  td {
    font-weight: 600;
    color: var(--el-text-color-primary);
    background: var(--el-fill-color-light);
    border-bottom: none;
  }
}

.col-loc {
  width: 22%;
}

.col-lot {
  width: 16%;
}

.col-qty {
  width: 12%;
  text-align: right;
}

.col-amount,
.col-impact {
  width: 12%;
  text-align: right;
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}
</style>
