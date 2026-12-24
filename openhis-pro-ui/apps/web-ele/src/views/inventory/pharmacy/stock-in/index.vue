<!-- 鑽埧鍏ュ簱鍗曪細宸ヤ綔绔?+ 渚ф爮鍗＄墖闃熷垪 + 鍙充晶鏄庣粏锛涘竷灞€涓庤嵂搴撳嚭搴撳崟瀵归綈銆?-->
<script lang="ts" setup>
import type { WarehouseOptionDto } from '#/api/inventory/pharmacy/stock-in';
import type { ApiOptionItem } from '#/types/api-response';

import { computed, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';

import {
  initPharmacyStockInWorkbenchApi,
  pagePharmacyStockInWorkbenchListApi,
} from '#/api/inventory/pharmacy/stock-in';
import WarehouseDocWorkstation from '#/components/warehouse/warehouse-doc-workstation.vue';
import {
  INV_DOC_READONLY_SHELL_HINT,
  warnInventoryDocRestriction,
} from '#/utils/inventory/inventory-doc-restrictions';
import {
  INV_ALL_LOCATIONS_FILTER_ID,
  normalizeSidebarLocationFilterValue,
  resolveDefaultAllLocationsFilterValue,
} from '#/utils/inventory/inventory-workbench-list';

import PharmacyStockInAsidePane from './pharmacy-stock-in-aside-pane.vue';
import PharmacyStockInMainPane from './pharmacy-stock-in-main-pane.vue';

defineOptions({
  name: 'InventoryPharmacyStockInPage',
});

const route = useRoute();

function createDefaultMonthRange(): [string, string] {
  const d = new Date();
  const y = d.getFullYear();
  const m = d.getMonth();
  const pad = (n: number) => String(n).padStart(2, '0');
  const start = `${y}-${pad(m + 1)}-01`;
  const end = `${y}-${pad(m + 1)}-${pad(d.getDate())}`;
  return [start, end];
}

const queryParams = ref<{
  keyword?: string;
}>({
  keyword: '',
});

const listDateRange = ref<[string, string] | null>(createDefaultMonthRange());

const listKeywordModel = computed({
  get: () => queryParams.value.keyword ?? '',
  set: (v: string) => {
    queryParams.value.keyword = v;
  },
});

const tableForm = ref<{
  purposeLocationId?: number | string;
  sourceLocationId?: number | string;
  locationStoreId?: number | string;
}>({
  purposeLocationId: INV_ALL_LOCATIONS_FILTER_ID,
  sourceLocationId: INV_ALL_LOCATIONS_FILTER_ID,
});

const cabinetListOptions = ref<Record<string, unknown>[]>([]);
const pharmacyCabinetListOptions = ref<Record<string, unknown>[]>([]);
const warehouseRawOptions = ref<WarehouseOptionDto[]>([]);
const pharmacyRawOptions = ref<WarehouseOptionDto[]>([]);

const orderList = ref<Record<string, unknown>[]>([]);
const selectedOrder = ref<null | Record<string, unknown>>(null);

const mainPaneResetKey = ref(0);

const itemTableTypeOptions = ref<ApiOptionItem[]>([]);

const isAddDisabled = ref(true);

function handleAdd() {
  warnInventoryDocRestriction(INV_DOC_READONLY_SHELL_HINT.stockIn);
}

/** 渚ф爮鍗＄墖搴撴埧涓€琛岋細鑽夌鐢ㄥ綋鍓嶇瓫閫夌殑婧愯嵂搴撯啋鐩殑鑽埧鍚嶇О锛堜笌鍑哄簱鍗曞崱鐗囧悓鏋勶級銆?*/
function resolvePharmacyStockInQueueWarehouseLine(
  row: Record<string, unknown>,
): string | undefined {
  if (!row._draft) {
    return undefined;
  }
  const sid = row.sourceLocationId ?? tableForm.value.sourceLocationId;
  const pid = row.purposeLocationId ?? tableForm.value.purposeLocationId;
  const wh = cabinetListOptions.value;
  const ph = pharmacyCabinetListOptions.value;
  const labelOf = (id: unknown, lists: Record<string, unknown>[][]): string => {
    if (id === undefined || id === null || id === '') return '';
    const idStr = String(id);
    for (const list of lists) {
      for (const o of list) {
        const v = o.id ?? o.value;
        if (String(v) === idStr) return String(o.name ?? o.label ?? '').trim();
      }
    }
    return '';
  };
  const sn = labelOf(sid, [wh]);
  const pn = labelOf(pid, [ph]);
  if (sn && pn && sn !== pn) return `${sn} 鈫?${pn}`;
  if (sn) return sn;
  if (pn) return pn;
  return undefined;
}

/** 浠庨槦鍒楄瑙ｆ瀽鍏ュ簱鍗曞彿銆?*/
function resolvePharmacyStockInBusNo(row?: null | Record<string, unknown>): string | undefined {
  if (!row) return undefined;
  for (const k of ['busNo', 'supplyBusNo', 'orderBusNo']) {
    const raw = row[k];
    if (raw === undefined || raw === null) continue;
    const s = String(raw).trim();
    if (s !== '') return s;
  }
  return undefined;
}

const selectedBusNo = computed(() => {
  const o = selectedOrder.value;
  if (!o) return '';
  return resolvePharmacyStockInBusNo(o) ?? '';
});

const isDraftOrder = computed(() => false);

/** 鍒濆鍖栵細鑽埧鍏ュ簱 init 杩斿洖鑽簱浣嶃€佽嵂鎴夸綅鍙婇」鐩被鍨嬬瓑涓嬫媺銆?*/
async function init() {
  try {
    const wh = await initPharmacyStockInWorkbenchApi();
    cabinetListOptions.value = wh.cabinetListOptions ?? [];
    warehouseRawOptions.value = wh.warehouseRawOptions ?? [];
    pharmacyRawOptions.value = wh.pharmacyRawOptions ?? [];
    pharmacyCabinetListOptions.value = wh.pharmacyCabinetListOptions ?? [];
    itemTableTypeOptions.value = wh.itemTableTypeOptions ?? [];
    tableForm.value.sourceLocationId = resolveDefaultAllLocationsFilterValue(
      cabinetListOptions.value,
    );
    tableForm.value.purposeLocationId = resolveDefaultAllLocationsFilterValue(
      pharmacyCabinetListOptions.value,
    );
  } catch {
    itemTableTypeOptions.value = [];
    cabinetListOptions.value = [];
    pharmacyCabinetListOptions.value = [];
    warehouseRawOptions.value = [];
    pharmacyRawOptions.value = [];
  }
}

/** 鎷夊彇宸︿晶鍏ュ簱鍗曞垪琛ㄣ€?*/
async function getList() {
  const dr = listDateRange.value;
  try {
    const data = await pagePharmacyStockInWorkbenchListApi({
      keyword: queryParams.value.keyword,
      purposeLocationId: normalizeSidebarLocationFilterValue(tableForm.value.purposeLocationId),
      sourceLocationId: normalizeSidebarLocationFilterValue(tableForm.value.sourceLocationId),
      locationStoreId: tableForm.value.locationStoreId,
      ...(dr?.[0] ? { applyTimeBegin: dr[0] } : {}),
      ...(dr?.[1] ? { applyTimeEnd: dr[1] } : {}),
    });
    orderList.value = data.records ?? [];
  } catch {
    orderList.value = [];
  }
}

function handleOrderClick(order: Record<string, unknown>) {
  selectedOrder.value = order;
}

/** 鍒犻櫎鎴愬姛锛氬洖鍒扮┖閫夊苟鍒锋柊鍒楄〃銆?*/
async function handleDocumentRemoved() {
  selectedOrder.value = null;
  mainPaneResetKey.value += 1;
  await getList();
}

watch(
  () => route.query,
  async (newQuery) => {
    const busNo = newQuery.busNo;
    if (!busNo || Array.isArray(busNo)) return;
    if (
      (tableForm.value.sourceLocationId === undefined ||
        tableForm.value.purposeLocationId === undefined) &&
      cabinetListOptions.value.length === 0
    ) {
      await init();
    }
    queryParams.value.keyword = busNo;
    await getList();
    const row = orderList.value.find((item) => resolvePharmacyStockInBusNo(item) === String(busNo));
    if (!row) return;
    selectedOrder.value = row;
  },
  { immediate: true },
);

onMounted(async () => {
  await init();
  await getList();
});
</script>

<template>
  <WarehouseDocWorkstation
    queue-title=""
    aside-dense
    :show-aside-filter="false"
    :show-toolbar="false"
  >
    <template #aside-queue>
      <PharmacyStockInAsidePane
        v-model:date-range="listDateRange"
        v-model:keyword="listKeywordModel"
        v-model:purpose-location-id="tableForm.purposeLocationId"
        v-model:source-location-id="tableForm.sourceLocationId"
        v-model:location-store-id="tableForm.locationStoreId"
        :add-disabled="isAddDisabled"
        :cabinet-list-options="cabinetListOptions"
        :orders="orderList"
        :pharmacy-list-options="pharmacyCabinetListOptions"
        :resolve-queue-warehouse-line="resolvePharmacyStockInQueueWarehouseLine"
        :selected-order="selectedOrder"
        @add="handleAdd"
        @search="getList"
        @select="handleOrderClick"
      />
    </template>

    <PharmacyStockInMainPane
      :queue-card-row="selectedOrder"
      class="min-h-0 flex-1"
      :bus-no="selectedBusNo"
      :is-draft-order="isDraftOrder"
      :item-table-type-options="itemTableTypeOptions"
      :pharmacy-options="pharmacyRawOptions"
      :reset-key="mainPaneResetKey"
      :sidebar-purpose-location-id="tableForm.purposeLocationId"
      :sidebar-source-location-id="tableForm.sourceLocationId"
      :warehouse-options="warehouseRawOptions"
      @document-removed="handleDocumentRemoved"
    />
  </WarehouseDocWorkstation>
</template>
