<!-- 鑽簱鍑哄簱鍗曪細宸ヤ綔绔?+ 渚ф爮鍗＄墖闃熷垪 + 鍙充晶鏄庣粏锛涘竷灞€瀵归綈杩涜揣鍗曘€?-->
<script lang="ts" setup>
import type {
  StockOutFormInitOptionDto,
  StockOutListRowDto,
  WarehouseOptionDto,
} from '#/api/inventory/warehouse/stock-out';
import type { ApiOptionItem } from '#/types/api-response';

import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';

import { formatDateTime } from '@zxplat/utils';

import {
  initWarehouseStockOutApi,
  pageWarehouseStockOutListApi,
} from '#/api/inventory/warehouse/stock-out-workbench';
import WarehouseDocWorkstation from '#/components/warehouse/warehouse-doc-workstation.vue';
import {
  INV_ALL_LOCATIONS_FILTER_ID,
  enrichStockOutQueueCardRow,
  normalizeSidebarLocationFilterValue,
  pickWorkbenchOrderAfterSave,
  resolveDefaultAllLocationsFilterValue,
} from '#/utils/inventory/inventory-workbench-list';
import {
  clearInvDocClientDraftCachesForScene,
  clearInvDocDraftCache,
  INV_DOC_DRAFT_SCENE,
  mergeInvDocDraftCardsIntoQueue,
} from '#/utils/inventory/inv-doc-draft-cache';

import StockOutAsidePane from './stock-out-aside-pane.vue';
import StockOutMainPane from './stock-out-main-pane.vue';

defineOptions({
  name: 'InventoryWarehouseStockOutPage',
});

const STOCK_OUT_DRAFT_SCENE = INV_DOC_DRAFT_SCENE.warehouseStockOut;
/**
 * createStockOut / updateStockOut 蹇呭～缁忔墜浜?{@code practitionerId}锛堝尰鍔′汉鍛樹富閿級銆? * TODO: 鏀逛负鍗曞ご閫夐」缁戝畾锛涘綋鍓嶄负鑱旇皟鍗犱綅锛堜笌杩涜揣鍗曞悓鍙ｅ緞锛夈€? */
const STOCK_OUT_PRACTITIONER_ID_STUB = '1';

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
  applyTime?: string;
  /** 侧栏货位筛：行上源或目的任一匹配 */
  locationStoreId?: number | string;
  purposeLocationId?: number | string;
  sourceLocationId?: number | string;
}>({
  purposeLocationId: INV_ALL_LOCATIONS_FILTER_ID,
  sourceLocationId: INV_ALL_LOCATIONS_FILTER_ID,
});

const cabinetListOptions = ref<Record<string, unknown>[]>([]);
const pharmacyCabinetListOptions = ref<Record<string, unknown>[]>([]);
const warehouseRawOptions = ref<WarehouseOptionDto[]>([]);
const pharmacyRawOptions = ref<WarehouseOptionDto[]>([]);

function mapInitItemTableTypes(opts: StockOutFormInitOptionDto[]): ApiOptionItem[] {
  return opts.map((o) => ({
    label: String(o.label ?? ''),
    value: String(o.value ?? ''),
    sort:
      o.sort !== undefined && o.sort !== '' && Number.isFinite(Number(o.sort))
        ? Number(o.sort)
        : undefined,
  }));
}

const orderList = ref<Record<string, unknown>[]>([]);
const selectedOrder = ref<null | Record<string, unknown>>(null);

const mainPaneResetKey = ref(0);
const mainPaneRef = ref<InstanceType<typeof StockOutMainPane> | null>(null);

/** 涓庤繘璐у崟 init 鐨勩€岄」鐩被鍨嬨€嶅悓鏋勶紝浼犲叆涓诲尯閫夊搧 productTableName */
const itemTableTypeOptions = ref<ApiOptionItem[]>([]);

const isAddDisabled = ref(false);

function isDraftOrderRow(row?: null | Record<string, unknown>): boolean {
  return Boolean(row?._draft);
}

/** 鏂板缓鎴栨寜宸叉湁 clientDraftId 鎭㈠鑽夌鍗＄墖 */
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
    supplierId_dictText: String(cardMeta?.supplierId_dictText ?? ''),
    typeEnum_enumText: String(cardMeta?.typeEnum_enumText ?? ''),
    applyTime: String(cardMeta?.applyTime ?? formatDateTime(new Date())),
    applicantId_dictText: String(cardMeta?.applicantId_dictText ?? ''),
    totalAmount: cardMeta?.totalAmount,
  };
}

/** 涓㈠純渚ф爮涓婄幇鏈夎崏绋垮崱鐗囨椂鍚屾娓?session 缂撳瓨 */
function discardSidebarDraftCaches(): void {
  for (const row of orderList.value.filter((r) => r._draft)) {
    const id = String(row._clientDraftId ?? '').trim();
    if (id) clearInvDocDraftCache(STOCK_OUT_DRAFT_SCENE, id);
  }
  clearInvDocClientDraftCachesForScene(STOCK_OUT_DRAFT_SCENE);
}

/** 杩涘叆椤垫椂鎶?session 鑽夌鍗＄墖鍚堝苟杩涢槦鍒楋紝骞堕€変腑鏈€杩戜竴鏉?*/
function rehydrateDraftCardsFromSession(): void {
  const merged = mergeInvDocDraftCardsIntoQueue({
    scene: STOCK_OUT_DRAFT_SCENE,
    orderList: orderList.value,
    buildDraftRow: (clientDraftId, cardMeta) => createDraftOrderRow(clientDraftId, cardMeta),
  });
  orderList.value = merged.orderList;
  if (!selectedOrder.value && merged.inserted[0]) {
    selectedOrder.value = merged.inserted[0];
    isAddDisabled.value = true;
  }
}

/** 渚ф爮鍗＄墖搴撴埧涓€琛岋細鑽夌鐢ㄥ綋鍓嶇瓫閫夌殑婧愯嵂搴撯啋鐩殑鑽埧鍚嶇О锛堜笌杩涜揣鍗曞崱鐗囥€屽簱鎴裤€嶅睍绀哄榻愶級銆?*/
function resolveStockOutQueueWarehouseLine(row: Record<string, unknown>): string | undefined {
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

/** 浠庨槦鍒楄瑙ｆ瀽鍑哄簱鍗曞彿銆?*/
function resolveStockOutBusNo(row?: null | Record<string, unknown>): string | undefined {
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
  return resolveStockOutBusNo(o) ?? '';
});

const isDraftOrder = computed(() => Boolean(selectedOrder.value?._draft));

/** 褰撳墠渚ф爮鑽夌鐨勭ǔ瀹氬鎴风 id */
const selectedClientDraftId = computed(() => {
  const o = selectedOrder.value;
  if (!o?._draft) return '';
  return String(o._clientDraftId ?? '').trim();
});

/** 鍒濆鍖栵細鑽簱鍑哄簱 init 鍚屾椂杩斿洖鑽簱浣嶃€佽嵂鎴夸綅鍙婇」鐩被鍨?鐘舵€佺瓑涓嬫媺銆?*/
async function init() {
  try {
    const wh = await initWarehouseStockOutApi();
    cabinetListOptions.value = wh.cabinetListOptions ?? [];
    warehouseRawOptions.value = wh.warehouseOptions ?? [];
    pharmacyRawOptions.value = wh.pharmacyLocationOptions ?? [];
    pharmacyCabinetListOptions.value = wh.pharmacyCabinetListOptions ?? [];
    itemTableTypeOptions.value = mapInitItemTableTypes(wh.inboundItemTableTypeOptions ?? []);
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

/** 鎷夊彇宸︿晶鍑哄簱鍗曞垪琛ㄥ苟涓庢湰鍦拌崏绋垮悎骞躲€?*/
async function getList() {
  const dr = listDateRange.value;
  const draftRows = orderList.value.filter((r) => r._draft);
  try {
    const data = await pageWarehouseStockOutListApi({
      keyword: queryParams.value.keyword,
      locationStoreId: tableForm.value.locationStoreId,
      purposeLocationId: normalizeSidebarLocationFilterValue(tableForm.value.purposeLocationId),
      sourceLocationId: normalizeSidebarLocationFilterValue(tableForm.value.sourceLocationId),
      ...(dr?.[0] ? { applyTimeBegin: dr[0] } : {}),
      ...(dr?.[1] ? { applyTimeEnd: dr[1] } : {}),
    });
    const records = (data.records ?? []).map((r) =>
      enrichStockOutQueueCardRow(r as Record<string, unknown>, {
        sourceOptions: cabinetListOptions.value as {
          locationId?: unknown;
          displayName?: string;
          value?: unknown;
          label?: string;
        }[],
        purposeOptions: pharmacyCabinetListOptions.value as {
          locationId?: unknown;
          displayName?: string;
          value?: unknown;
          label?: string;
        }[],
      }),
    );
    orderList.value = [...draftRows, ...records];
  } catch {
    orderList.value = [...draftRows];
  }
}

/** 鏂板鑽夌锛氭彃鍏ラ槦鍒楀苟娓呯┖鍙充晶寰呭綍鍏ャ€?*/
function handleAdd() {
  discardSidebarDraftCaches();
  const draft = createDraftOrderRow();
  orderList.value = [draft, ...orderList.value.filter((r) => !r._draft)];
  selectedOrder.value = draft;
  tableForm.value.applyTime = formatDateTime(new Date());
  mainPaneResetKey.value += 1;
  nextTick(() => {
    isAddDisabled.value = true;
  });
}

/** 鐐瑰嚮闃熷垪鍗＄墖锛氳崏绋夸粎鍒囩姸鎬侊紱宸插瓨鍗曟嵁鎷夎鎯呫€?*/
function handleOrderClick(order: Record<string, unknown>) {
  selectedOrder.value = order;
  if (isDraftOrderRow(order)) {
    // 鍒囧洖鑽夌鐢变富鍖?sync 鎭㈠缂撳瓨锛涘嬁 bump resetKey锛屽惁鍒欎細鍐叉帀鎭㈠鍐呭
    return;
  }
  isAddDisabled.value = false;
}

/** 鍚屾鑽夌鍗＄墖涓庝晶鏍忕瓫閫夐」涓婄殑婧?鐩殑搴撲綅鍙婅揣浣嶏紙鍏宠仈璇烽甯﹀叆鍚庡埛鏂板乏渚у睍绀猴級銆?*/
/**
 * 同步草稿卡片与侧栏筛的源/目的库房（关联请领带入后刷新左侧）。
 * 货位已下沉到明细行，侧栏 locationStoreId 不由草稿头刷写。
 */
function syncDraftHeadContext(payload: {
  originalBusNo?: string;
  purposeLocationId?: number | string;
  sourceLocationId?: number | string;
}) {
  const draft = selectedOrder.value;
  if (!draft?._draft) return;
  if (payload.sourceLocationId !== undefined && payload.sourceLocationId !== null) {
    draft.sourceLocationId = payload.sourceLocationId;
    tableForm.value.sourceLocationId = payload.sourceLocationId;
  }
  if (payload.purposeLocationId !== undefined && payload.purposeLocationId !== null) {
    draft.purposeLocationId = payload.purposeLocationId;
    tableForm.value.purposeLocationId = payload.purposeLocationId;
  }
  if (payload.originalBusNo?.trim()) {
    draft.originalBusNo = payload.originalBusNo.trim();
  }
}

/** 浠庤棰嗗崟鏂板缓锛氬乏渚ф彃鍏ヨ崏绋垮苟甯﹀叆鏄庣粏銆?*/
async function handleCreateFromRequisition(row: StockOutListRowDto) {
  discardSidebarDraftCaches();
  const draft = createDraftOrderRow();
  orderList.value = [draft, ...orderList.value.filter((r) => !r._draft)];
  selectedOrder.value = draft;
  tableForm.value.applyTime = formatDateTime(new Date());
  mainPaneResetKey.value += 1;
  await nextTick();
  isAddDisabled.value = true;
  await mainPaneRef.value?.applyLinkablePharmacyRequisitionToDraft(row);
}

function handleDraftHeadSynced(payload: {
  originalBusNo?: string;
  purposeLocationId?: number | string;
  sourceLocationId?: number | string;
}) {
  syncDraftHeadContext(payload);
}

/** 淇濆瓨鎴愬姛锛氭竻鑽夌銆佸埛鏂板苟鍥為€夊綋鍓嶅崟鍙枫€?*/
async function handleDocumentSaved(payload: { busNo?: string }) {
  orderList.value = orderList.value.filter((r) => !r._draft);
  await getList();
  const busNo = payload.busNo?.trim();
  if (!busNo) return;
  selectedOrder.value = pickWorkbenchOrderAfterSave(orderList.value, busNo, resolveStockOutBusNo);
  isAddDisabled.value = false;
}

/** 鍒犻櫎鎴愬姛锛氬洖鍒扮┖閫夊苟鍒锋柊鍒楄〃銆?*/
async function handleDocumentRemoved() {
  if (selectedOrder.value?._draft) {
    const id = String(selectedOrder.value._clientDraftId ?? '').trim();
    if (id) clearInvDocDraftCache(STOCK_OUT_DRAFT_SCENE, id);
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
    if (
      (tableForm.value.sourceLocationId === undefined ||
        tableForm.value.purposeLocationId === undefined) &&
      cabinetListOptions.value.length === 0
    ) {
      await init();
    }
    queryParams.value.keyword = busNo;
    await getList();
    const row = orderList.value.find((item) => resolveStockOutBusNo(item) === String(busNo));
    if (!row) return;
    selectedOrder.value = row;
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
    :show-aside-filter="false"
    :show-toolbar="false"
  >
    <template #aside-queue>
      <StockOutAsidePane
        v-model:date-range="listDateRange"
        v-model:keyword="listKeywordModel"
        v-model:purpose-location-id="tableForm.purposeLocationId"
        v-model:location-store-id="tableForm.locationStoreId"
        v-model:source-location-id="tableForm.sourceLocationId"
        :add-disabled="isAddDisabled"
        :cabinet-list-options="cabinetListOptions"
        :orders="orderList"
        :pharmacy-list-options="pharmacyCabinetListOptions"
        :resolve-queue-warehouse-line="resolveStockOutQueueWarehouseLine"
        :selected-order="selectedOrder"
        @add="handleAdd"
        @search="getList"
        @select="handleOrderClick"
      />
    </template>

    <StockOutMainPane
      :queue-card-row="selectedOrder"
      ref="mainPaneRef"
      class="min-h-0 flex-1"
      :apply-time="tableForm.applyTime"
      :bus-no="selectedBusNo"
      :client-draft-id="selectedClientDraftId"
      :practitioner-id="STOCK_OUT_PRACTITIONER_ID_STUB"
      :is-draft-order="isDraftOrder"
      :item-table-type-options="itemTableTypeOptions"
      :pharmacy-options="pharmacyRawOptions"
      :reset-key="mainPaneResetKey"
      :sidebar-purpose-location-id="tableForm.purposeLocationId"
      :sidebar-source-location-id="tableForm.sourceLocationId"
      :warehouse-options="warehouseRawOptions"
      @create-from-requisition="handleCreateFromRequisition"
      @document-removed="handleDocumentRemoved"
      @document-saved="handleDocumentSaved"
      @draft-head-synced="handleDraftHeadSynced"
    />
  </WarehouseDocWorkstation>
</template>
