<script lang="ts" setup>
/**
 * UI 样式典型 · L4 行内编辑（住院护士站划价弹窗）。
 * 使用真实 BatchPricingDialog；右侧已选清单为 L4 代表区。
 */
import type { BatchPricingSelectedItem } from '#/views/inpatient/nurse-station/inpatient-billing/components/batch-pricing-dialog.vue';
import type { NurseStationPricingCatalogRowDto } from '#/api/inpatient/nurse-station/inpatient-nurse-station-inpatient-billing.types';
import type { PricingCatalogCategory } from '#/views/inpatient/nurse-station/inpatient-billing/services/map-nurse-station-inpatient-billing';

import { computed, onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import dayjs from 'dayjs';
import { ElButton, ElMessage } from 'element-plus';

import {
  buildPricingCatalogRowKey,
  convertPricingQtyBetweenBandKinds,
  normalizePricingCatalogRow,
  PRICING_BAND_KIND_PACKAGE,
  PRICING_BAND_KIND_SPLIT,
  resolvePricingDefaultBandKind,
  resolvePricingDisplayUnitCode,
  resolvePricingDisplayUnitName,
  resolvePricingDisplayUnitPrice,
} from '#/views/inpatient/nurse-station/inpatient-billing/services/map-nurse-station-inpatient-billing';
import BatchPricingDialog from '#/views/inpatient/nurse-station/inpatient-billing/components/batch-pricing-dialog.vue';
import {
  calcMoneyLineTotal,
  sumMoneyThenSettle,
} from '#/utils/format/money-scale';

import './l4-nurse-pricing-dialog-demo.css';

defineOptions({ name: 'DemoUiSpecL4NursePricingDialogPage' });

const dialogVisible = ref(false);
const projectType = ref<PricingCatalogCategory>('device');
const projectKeyword = ref('');
const batchPricingTime = ref(dayjs().format('YYYY-MM-DD HH:mm:ss'));
const positiveQuantityOnly = ref(true);
const catalogLoading = ref(false);
const catalogPageNo = ref(1);
const catalogPageSize = ref(30);

/** demo 目录样例（真实弹窗结构） */
const catalogRows = ref<NurseStationPricingCatalogRowDto[]>([
  {
    productDefinitionId: '9001',
    name: '一次性注射器',
    totalVolume: '5ml',
    unitName: '支',
    unitPrice: 1.2,
    lotNumber: 'LOT202601',
    remainingQuantity: 120,
    availableQuantityText: '120支',
    unitBands: [
      { bandKind: PRICING_BAND_KIND_SPLIT, unitCode: 'PC', unitName: '支', unitPrice: 1.2 },
      { bandKind: PRICING_BAND_KIND_PACKAGE, unitCode: 'BOX', unitName: '盒', unitPrice: 12 },
    ],
  },
  {
    productDefinitionId: '9002',
    name: '输液器',
    totalVolume: '普通型',
    unitName: '套',
    unitPrice: 3.5,
    lotNumber: 'LOT202602',
    remainingQuantity: 80,
    availableQuantityText: '80套',
    unitBands: [
      { bandKind: PRICING_BAND_KIND_SPLIT, unitCode: 'SET', unitName: '套', unitPrice: 3.5 },
    ],
  },
  {
    productDefinitionId: '9003',
    name: '无菌纱布',
    totalVolume: '8*10cm',
    unitName: '包',
    unitPrice: 2.1,
    lotNumber: 'LOT202603',
    remainingQuantity: 200,
    availableQuantityText: '200包',
    unitBands: [
      { bandKind: PRICING_BAND_KIND_SPLIT, unitCode: 'PKG', unitName: '包', unitPrice: 2.1 },
    ],
  },
]);

const selectedMap = ref<Map<string, BatchPricingSelectedItem>>(new Map());

const selectedItems = computed(() => [...selectedMap.value.values()]);

const selectedQuantityTotal = computed(() =>
  selectedItems.value.reduce((sum, item) => sum + (Number(item.quantity) || 0), 0),
);

const selectedAmountTotal = computed(() =>
  sumMoneyThenSettle(
    selectedItems.value.map((item) => calcMoneyLineTotal(item.displayUnitPrice, item.quantity)),
  ),
);

const catalogTotal = computed(() => catalogRows.value.length);

function openDialog() {
  dialogVisible.value = true;
}

function handleCatalogRowClick(row: NurseStationPricingCatalogRowDto) {
  const category = projectType.value;
  const catalog = normalizePricingCatalogRow(row, category);
  const rowKey = buildPricingCatalogRowKey(catalog, category);
  const nextMap = new Map(selectedMap.value);
  const existing = nextMap.get(rowKey);
  if (existing) {
    nextMap.set(rowKey, { ...existing, quantity: existing.quantity + 1 });
    selectedMap.value = nextMap;
    return;
  }
  const selectedBandKind = resolvePricingDefaultBandKind(catalog, category);
  nextMap.set(rowKey, {
    rowKey,
    catalog,
    category,
    quantity: 1,
    selectedBandKind,
    displayUnitPrice: resolvePricingDisplayUnitPrice(catalog, selectedBandKind),
    displayUnitCode: resolvePricingDisplayUnitCode(catalog, selectedBandKind),
    displayUnitName: resolvePricingDisplayUnitName(catalog, selectedBandKind),
  });
  selectedMap.value = nextMap;
}

function handleQuantityChange(rowKey: string, value: null | number | undefined) {
  const target = selectedMap.value.get(rowKey);
  if (!target) return;
  const nextMap = new Map(selectedMap.value);
  nextMap.set(rowKey, { ...target, quantity: !value || value < 1 ? 1 : value });
  selectedMap.value = nextMap;
}

function handleBandKindChange(rowKey: string, bandKind: string) {
  const target = selectedMap.value.get(rowKey);
  if (!target) return;
  const nextKind = String(bandKind ?? '').trim().toUpperCase();
  if (!nextKind || nextKind === target.selectedBandKind) return;
  const nextQty = convertPricingQtyBetweenBandKinds(
    target.quantity,
    target.selectedBandKind,
    nextKind,
    target.catalog,
  );
  const nextMap = new Map(selectedMap.value);
  nextMap.set(rowKey, {
    ...target,
    quantity: nextQty,
    selectedBandKind: nextKind,
    displayUnitPrice: resolvePricingDisplayUnitPrice(target.catalog, nextKind),
    displayUnitCode: resolvePricingDisplayUnitCode(target.catalog, nextKind),
    displayUnitName: resolvePricingDisplayUnitName(target.catalog, nextKind),
  });
  selectedMap.value = nextMap;
}

function handleRemoveItem(rowKey: string) {
  const nextMap = new Map(selectedMap.value);
  nextMap.delete(rowKey);
  selectedMap.value = nextMap;
}

function handleClearSelected() {
  selectedMap.value = new Map();
}

function handleSubmit() {
  ElMessage.success(`demo：已确认划价 ${selectedItems.value.length} 项（不落库）`);
  dialogVisible.value = false;
}

function handleCancel() {
  dialogVisible.value = false;
}

onMounted(() => {
  const first = catalogRows.value[0];
  if (first) {
    handleCatalogRowClick(first);
  }
  dialogVisible.value = true;
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-[var(--el-bg-color-page)] !p-0"
  >
    <div class="demo-ui-spec-l4-pricing">
      <div class="demo-ui-spec-l4-pricing__hint">
        <div>
          <div class="demo-ui-spec-l4-pricing__title">L4 · 住院护士站划价弹窗</div>
          <p class="demo-ui-spec-l4-pricing__desc">
            真实组件 BatchPricingDialog。L4 看右侧「已选清单」行内改数量/单位/删除；左侧为选品目录。
          </p>
        </div>
        <ElButton type="primary" @click="openDialog">打开划价弹窗</ElButton>
      </div>

      <BatchPricingDialog
        v-model="dialogVisible"
        title="批量划价（UI 样式典型）"
        can-operate-billing
        patient-label="demo患者 / 01床"
        mode-label="直接划价"
        :project-type="projectType"
        :project-keyword="projectKeyword"
        :batch-pricing-time="batchPricingTime"
        :catalog-rows="catalogRows"
        :catalog-loading="catalogLoading"
        :catalog-page-no="catalogPageNo"
        :catalog-page-size="catalogPageSize"
        :catalog-total="catalogTotal"
        :positive-quantity-only="positiveQuantityOnly"
        :selected-items="selectedItems"
        :selected-quantity-total="selectedQuantityTotal"
        :selected-amount-total="selectedAmountTotal"
        @update:project-keyword="projectKeyword = $event"
        @update:batch-pricing-time="batchPricingTime = $event"
        @update:positive-quantity-only="positiveQuantityOnly = $event"
        @project-type-change="projectType = $event"
        @catalog-row-click="handleCatalogRowClick"
        @quantity-change="handleQuantityChange"
        @band-kind-change="handleBandKindChange"
        @remove-item="handleRemoveItem"
        @clear-selected="handleClearSelected"
        @submit="handleSubmit"
        @cancel="handleCancel"
        @catalog-search="catalogLoading = false"
        @catalog-page-change="catalogPageNo = $event"
      />
    </div>
  </Page>
</template>
