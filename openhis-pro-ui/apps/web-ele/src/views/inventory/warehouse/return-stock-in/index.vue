<!-- 閫€璐у叆搴撳崟锛氬彧璇诲３鍗曞彴璐︼紙閫€搴?agree 鑷姩鐢熸垚锛夈€?-->
<script lang="ts" setup>
import type { LocationOptionDto } from '#/api/inventory/warehouse/return-stock-in';

import { computed, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';

import {
  loadReturnStockInFormInitApi,
  mapReturnStockInInitToCabinetRows,
  pageReturnStockInWorkbenchListApi,
} from '#/api/inventory/warehouse/return-stock-in';
import WarehouseDocWorkstation from '#/components/warehouse/warehouse-doc-workstation.vue';
import {
  enrichStockOutQueueCardRow,
  INV_ALL_LOCATIONS_FILTER_ID,
  resolveDefaultAllLocationsFilterValue,
} from '#/utils/inventory/inventory-workbench-list';

import ReturnStockInAsidePane from './return-stock-in-aside-pane.vue';
import ReturnStockInMainPane from './return-stock-in-main-pane.vue';

defineOptions({ name: 'InventoryWarehouseReturnStockInPage' });

const route = useRoute();

/** 渚ф爮榛樿鏃ユ湡锛氬綋鏈?1 鍙疯嚦褰撳ぉ */
function createDefaultMonthRange(): [string, string] {
  const d = new Date();
  const y = d.getFullYear();
  const m = d.getMonth();
  const pad = (n: number) => String(n).padStart(2, '0');
  return [`${y}-${pad(m + 1)}-01`, `${y}-${pad(m + 1)}-${pad(d.getDate())}`];
}

const queryParams = ref<{ keyword?: string }>({ keyword: '' });
const listDateRange = ref<[string, string] | null>(createDefaultMonthRange());
const listKeywordModel = computed({
  get: () => queryParams.value.keyword ?? '',
  set: (v: string) => {
    queryParams.value.keyword = v;
  },
});

const tableForm = ref<{ purposeLocationId?: number | string; locationStoreId?: number | string; }>({
  purposeLocationId: INV_ALL_LOCATIONS_FILTER_ID,
});

const warehouseRawOptions = ref<LocationOptionDto[]>([]);
const departmentRawOptions = ref<LocationOptionDto[]>([]);
const pharmacyRawOptions = ref<LocationOptionDto[]>([]);
const cabinetListOptions = ref<Record<string, unknown>[]>([]);
const orderList = ref<Record<string, unknown>[]>([]);
const selectedOrder = ref<null | Record<string, unknown>>(null);
const mainPaneResetKey = ref(0);
const LIST_PAGE_SIZE = 200;

/** 浠庨槦鍒楄瑙ｆ瀽涓氬姟鍗曞彿 */
function resolveBusNo(row?: null | Record<string, unknown>): string | undefined {
  if (!row) return undefined;
  for (const k of ['busNo', 'supplyBusNo', 'orderBusNo']) {
    const raw = row[k];
    if (raw === undefined || raw === null) continue;
    const s = String(raw).trim();
    if (s !== '') return s;
  }
  return undefined;
}

const selectedBusNo = computed(() => resolveBusNo(selectedOrder.value) ?? '');
/** 澹冲崟绂佹鑽夌鏂板缓 */
const isDraftOrder = computed(() => false);

function toQueueRow(r: Record<string, unknown>): Record<string, unknown> {
  return enrichStockOutQueueCardRow(r, {
    sourceOptions: pharmacyRawOptions.value,
    purposeOptions: warehouseRawOptions.value,
  });
}

/** 鍔犺浇鑽簱/鑽埧/绉戝閫夐」锛涗晶鏍忛粯璁ゃ€屽叏閮ㄥ簱鎴裤€?*/
async function init() {
  try {
    const res = await loadReturnStockInFormInitApi();
    const data = res.data;
    warehouseRawOptions.value = data?.warehouseOptions ?? [];
    departmentRawOptions.value = data?.departmentOptions ?? [];
    pharmacyRawOptions.value = data?.pharmacyOptions ?? [];
    cabinetListOptions.value = mapReturnStockInInitToCabinetRows(warehouseRawOptions.value);
    if (
      tableForm.value.purposeLocationId === undefined ||
      tableForm.value.purposeLocationId === null ||
      String(tableForm.value.purposeLocationId).trim() === '' ||
      tableForm.value.purposeLocationId === 0
    ) {
      tableForm.value.purposeLocationId = resolveDefaultAllLocationsFilterValue(
        cabinetListOptions.value,
      );
    }
  } catch {
    warehouseRawOptions.value = [];
    departmentRawOptions.value = [];
    pharmacyRawOptions.value = [];
    cabinetListOptions.value = [];
  }
}

/** 鍒锋柊鍘嗗彶閫€璐у叆搴撳崟闃熷垪锛堝簱浣?0 = 鍏ㄩ儴鍙鑽簱锛?*/
async function getList() {
  const dr = listDateRange.value;
  try {
    const { records } = await pageReturnStockInWorkbenchListApi({
      purposeLocationId: tableForm.value.purposeLocationId,
      keyword: queryParams.value.keyword?.trim() || undefined,
      applyTimeBegin: dr?.[0],
      applyTimeEnd: dr?.[1],
      locationStoreId: tableForm.value.locationStoreId,
      pageNo: 1,
      pageSize: LIST_PAGE_SIZE,
    });
    orderList.value = records.map((r) => toQueueRow(r as Record<string, unknown>));
  } catch {
    orderList.value = [];
  }
}

/** 閫変腑闃熷垪鍗＄墖 */
function handleOrderClick(order: Record<string, unknown>) {
  selectedOrder.value = order;
}

watch(
  () => route.query,
  async (newQuery) => {
    const busNo = newQuery.busNo;
    if (!busNo || Array.isArray(busNo)) return;
    if (tableForm.value.purposeLocationId === undefined && cabinetListOptions.value.length === 0) {
      await init();
    }
    queryParams.value.keyword = String(busNo);
    await getList();
    const row = orderList.value.find((item) => resolveBusNo(item) === String(busNo));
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
      <ReturnStockInAsidePane
        v-model:date-range="listDateRange"
        v-model:keyword="listKeywordModel"
        v-model:purpose-location-id="tableForm.purposeLocationId"
        v-model:location-store-id="tableForm.locationStoreId"
        :cabinet-list-options="cabinetListOptions"
        :orders="orderList"
        :selected-order="selectedOrder"
        @search="getList"
        @select="handleOrderClick"
      />
    </template>

    <ReturnStockInMainPane
      :queue-card-row="selectedOrder"
      class="min-h-0 flex-1"
      :bus-no="selectedBusNo"
      :is-draft-order="isDraftOrder"
      :reset-key="mainPaneResetKey"
      :sidebar-purpose-location-id="tableForm.purposeLocationId"
      :warehouse-options="warehouseRawOptions"
      :department-options="departmentRawOptions"
      :pharmacy-options="pharmacyRawOptions"
    />
  </WarehouseDocWorkstation>
</template>
