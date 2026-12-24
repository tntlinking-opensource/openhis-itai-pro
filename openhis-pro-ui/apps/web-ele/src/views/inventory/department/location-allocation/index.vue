<!-- 科室货位分配单：工作站 + 侧栏卡片队列 + 右侧明细。 -->
<script lang="ts" setup>
import type { ApiOptionItem } from '#/types/api-response';

import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';

import { formatDateTime } from '@zxplat/utils';

import { useUserStore } from '@zxplat/stores';

import {
  INV_ALL_LOCATIONS_FILTER_ID,
  INV_ITEM_TABLE_TYPE_DEVICE,
  mapInventoryPractitionerInitOptions,
  normalizeInventoryItemTableTypeOptions,
  normalizeSidebarLocationFilterValue,
  pickWorkbenchOrderAfterSave,
  resolveDefaultAllLocationsFilterValue,
} from '#/utils/inventory/inventory-workbench-list';
import {
  loadLocationAllocationFormInitApi,
  mapDeptLocationAllocationInitOptionsToApiItems,
  mapDeptLocationAllocationInitToCabinetRows,
  pageDeptLocationAllocationWorkbenchListApi,
  resolveDeptLocationAllocationLocationOptionsFromInit,
} from '#/api/inventory/department/location-allocation';
import WarehouseDocWorkstation from '#/components/warehouse/warehouse-doc-workstation.vue';
import {
  clearInvDocClientDraftCachesForScene,
  clearInvDocDraftCache,
  INV_DOC_DRAFT_SCENE,
  mergeInvDocDraftCardsIntoQueue,
} from '#/utils/inventory/inv-doc-draft-cache';

import LocationAllocationAsidePane from './location-allocation-aside-pane.vue';
import LocationAllocationMainPane from './location-allocation-main-pane.vue';

defineOptions({ name: 'InventoryDepartmentLocationAllocationPage' });

const LOCATION_ALLOCATION_DRAFT_SCENE = INV_DOC_DRAFT_SCENE.deptLocationAllocation;

const route = useRoute();
const userStore = useUserStore();

/** 侧栏默认日期：当月 1 号至今天。 */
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

const tableForm = ref<{ purposeLocationId?: number | string; locationStoreId?: number | string }>({
  purposeLocationId: INV_ALL_LOCATIONS_FILTER_ID,
});
const cabinetListOptions = ref<Record<string, unknown>[]>([]);
const locationOptions = ref<ApiOptionItem[]>([]);
const practitionerOptions = ref<ApiOptionItem[]>([]);
const itemTableTypeOptions = ref<ApiOptionItem[]>([]);
const orderList = ref<Record<string, unknown>[]>([]);
const selectedOrder = ref<null | Record<string, unknown>>(null);
const mainPaneResetKey = ref(0);
const isAddDisabled = ref(false);

/** 判断侧栏行是否为未落库草稿卡。 */
function isDraftOrderRow(row?: null | Record<string, unknown>): boolean {
  return Boolean(row?._draft);
}

/** 新建或按已有 clientDraftId 恢复草稿卡片。 */
function createDraftOrderRow(
  clientDraftId?: string,
  cardMeta?: Record<string, unknown>,
): Record<string, unknown> {
  const id =
    String(clientDraftId ?? '').trim() ||
    `draft:${Date.now()}:${Math.random().toString(36).slice(2, 9)}`;
  return {
    _draft: true,
    _clientDraftId: id,
    statusEnum_enumText: String(cardMeta?.statusEnum_enumText ?? '编辑中'),
    applyTime: String(cardMeta?.applyTime ?? formatDateTime(new Date())),
    applicantId_dictText: String(cardMeta?.applicantId_dictText ?? ''),
    totalAmount: cardMeta?.totalAmount,
  };
}

/** 丢弃侧栏现有草稿卡片时同步清 session 缓存。 */
function discardSidebarDraftCaches(): void {
  for (const row of orderList.value.filter((r) => r._draft)) {
    const id = String(row._clientDraftId ?? '').trim();
    if (id) clearInvDocDraftCache(LOCATION_ALLOCATION_DRAFT_SCENE, id);
  }
  clearInvDocClientDraftCachesForScene(LOCATION_ALLOCATION_DRAFT_SCENE);
}

/** 进入页时把 session 草稿卡片合并进队列，并选中最近一条。 */
function rehydrateDraftCardsFromSession(): void {
  const merged = mergeInvDocDraftCardsIntoQueue({
    scene: LOCATION_ALLOCATION_DRAFT_SCENE,
    orderList: orderList.value,
    buildDraftRow: (clientDraftId, cardMeta) => createDraftOrderRow(clientDraftId, cardMeta),
  });
  orderList.value = merged.orderList;
  if (!selectedOrder.value && merged.inserted[0]) {
    selectedOrder.value = merged.inserted[0];
    isAddDisabled.value = true;
  }
}

/** 从队列行解析业务单号。 */
function resolveBusNo(row?: null | Record<string, unknown>): string | undefined {
  if (!row) return undefined;
  for (const k of ['busNo', 'supplyBusNo']) {
    const raw = row[k];
    if (raw === undefined || raw === null) continue;
    const s = String(raw).trim();
    if (s !== '') return s;
  }
  return undefined;
}

const selectedBusNo = computed(() => resolveBusNo(selectedOrder.value) ?? '');
const isDraftOrder = computed(() => Boolean(selectedOrder.value?._draft));

/** 当前侧栏草稿的稳定客户端 id。 */
const selectedClientDraftId = computed(() => {
  const o = selectedOrder.value;
  if (!o?._draft) return '';
  return String(o._clientDraftId ?? '').trim();
});

/** 加载 init：科室库房 + 经手人 + 项目类型（含设备默认）。 */
async function init() {
  try {
    const res = await loadLocationAllocationFormInitApi();
    const data = res.data;
    const locationList = resolveDeptLocationAllocationLocationOptionsFromInit(data);
    locationOptions.value = mapDeptLocationAllocationInitOptionsToApiItems(locationList);
    practitionerOptions.value = mapInventoryPractitionerInitOptions(
      [data?.pharmacistOptions, data?.warehouseKeeperOptions],
      userStore.userInfo as null | Record<string, unknown>,
    );
    itemTableTypeOptions.value = normalizeInventoryItemTableTypeOptions(
      data?.inboundItemTableTypeOptions,
      INV_ITEM_TABLE_TYPE_DEVICE,
    );
    cabinetListOptions.value = mapDeptLocationAllocationInitToCabinetRows(locationList);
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
    locationOptions.value = [];
    practitionerOptions.value = [];
    itemTableTypeOptions.value = [];
    cabinetListOptions.value = [];
  }
}

/** 刷新侧栏历史货位分配单列表（保留草稿卡）。 */
async function getList() {
  const dr = listDateRange.value;
  const draftRows = orderList.value.filter((r) => r._draft);
  try {
    const { records } = await pageDeptLocationAllocationWorkbenchListApi({
      purposeLocationId: normalizeSidebarLocationFilterValue(tableForm.value.purposeLocationId),
      keyword: queryParams.value.keyword?.trim() || undefined,
      applyTimeBegin: dr?.[0],
      locationStoreId: tableForm.value.locationStoreId,
      applyTimeEnd: dr?.[1],
    });
    orderList.value = [...draftRows, ...(records as Record<string, unknown>[])];
  } catch {
    orderList.value = [...draftRows];
  }
}

/** 新增侧栏草稿并打开空白主区。 */
function handleAdd() {
  discardSidebarDraftCaches();
  const draft = createDraftOrderRow();
  orderList.value = [draft, ...orderList.value.filter((r) => !r._draft)];
  selectedOrder.value = draft;
  mainPaneResetKey.value += 1;
  nextTick(() => {
    isAddDisabled.value = true;
  });
}

/** 选中侧栏单据；切回草稿由主区 sync 恢复缓存，勿 bump resetKey。 */
function handleOrderClick(order: Record<string, unknown>) {
  selectedOrder.value = order;
  if (isDraftOrderRow(order)) {
    return;
  }
  isAddDisabled.value = false;
}

/** 保存成功后刷新队列并选中刚保存单号。 */
async function handleDocumentSaved(payload: { busNo?: string }) {
  orderList.value = orderList.value.filter((r) => !r._draft);
  await getList();
  const busNo = payload.busNo?.trim();
  if (!busNo) return;
  selectedOrder.value = pickWorkbenchOrderAfterSave(orderList.value, busNo, resolveBusNo);
  isAddDisabled.value = false;
}

/** 删除草稿或已落库单后同步侧栏。 */
async function handleDocumentRemoved() {
  if (selectedOrder.value?._draft) {
    const id = String(selectedOrder.value._clientDraftId ?? '').trim();
    if (id) clearInvDocDraftCache(LOCATION_ALLOCATION_DRAFT_SCENE, id);
    orderList.value = orderList.value.filter((r) => r !== selectedOrder.value);
    selectedOrder.value = null;
    mainPaneResetKey.value += 1;
    isAddDisabled.value = false;
    return;
  }
  orderList.value = orderList.value.filter((r) => !r._draft);
  selectedOrder.value = null;
  mainPaneResetKey.value += 1;
  isAddDisabled.value = false;
  await getList();
}

watch(
  () => route.query,
  async (newQuery) => {
    const busNo = newQuery.busNo;
    if (!busNo || Array.isArray(busNo)) return;
    const busNoText = String(busNo).trim();
    if (!busNoText) return;
    if (tableForm.value.purposeLocationId === undefined && cabinetListOptions.value.length === 0) {
      await init();
    }
    // 深链有单号：直接打开，不经侧栏日期/列表过滤
    selectedOrder.value = { busNo: busNoText, supplyBusNo: busNoText };
    isAddDisabled.value = false;
  },
  { immediate: true },
);

onMounted(async () => {
  await init();
  await getList();
  rehydrateDraftCardsFromSession();
});
</script>

<template>
  <WarehouseDocWorkstation
    queue-title=""
    aside-dense
    :show-aside="true"
    :show-aside-filter="false"
    :show-toolbar="false"
  >
    <template #aside-queue>
      <LocationAllocationAsidePane
        v-model:date-range="listDateRange"
        v-model:keyword="listKeywordModel"
        v-model:location-id="tableForm.purposeLocationId"
        v-model:location-store-id="tableForm.locationStoreId"
        :add-disabled="isAddDisabled"
        :cabinet-list-options="cabinetListOptions"
        :orders="orderList"
        :practitioner-option="practitionerOptions"
        :selected-order="selectedOrder"
        location-label="科室药房"
        add-label="新增货位分配单"
        queue-title="历史货位分配单"
        @add="handleAdd"
        @search="getList"
        @select="handleOrderClick"
      />
    </template>

    <LocationAllocationMainPane
      :queue-card-row="selectedOrder"
      class="min-h-0 flex-1"
      variant="department"
      :bus-no="selectedBusNo"
      :client-draft-id="selectedClientDraftId"
      :is-draft-order="isDraftOrder"
      :reset-key="mainPaneResetKey"
      :location-options="locationOptions"
      :practitioner-options="practitionerOptions"
      :item-table-type-options="itemTableTypeOptions"
      location-field-label="科室药房"
      head-section-title="科室货位分配单"
      @document-removed="handleDocumentRemoved"
      @document-saved="handleDocumentSaved"
    />
  </WarehouseDocWorkstation>
</template>