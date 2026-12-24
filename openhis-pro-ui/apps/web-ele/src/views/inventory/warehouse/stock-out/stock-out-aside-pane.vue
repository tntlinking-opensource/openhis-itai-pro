<!--
  鑽簱鍑哄簱鍗曞乏渚э細鍘嗗彶鍑哄簱鍗曟绱?+ 鍗＄墖闃熷垪 + 绌虹櫧鏂板锛堜粠璇烽鍗曟柊寤哄叆鍙ｅ湪鍙充晶鎿嶄綔鍖猴級銆?-->
<script setup lang="ts">
import type { ApiOptionItem } from '#/types/api-response';

import { computed, ref } from 'vue';

import { isSpecificInventoryLocationId } from '#/utils/inventory/inventory-workbench-list';

import { RotateCw, Search } from '@zxplat/icons';

import InvAsideLocationStoreFilter from '@inventory/components/inv-aside-location-store-filter.vue';
import InvAsideShell from '@inventory/components/inv-aside-shell.vue';
import InvPrimaryBtn from '@inventory/components/inv-primary-btn.vue';
import InvQueueCards from '@inventory/components/inv-queue-cards.vue';
import dayjs from 'dayjs';
import isoWeek from 'dayjs/plugin/isoWeek';
import { ElButton, ElDatePicker, ElInput, ElOption, ElSelect } from 'element-plus';

import SectionTitle from '#/components/layouts/section-title.vue';

defineOptions({ name: 'InventoryWarehouseStockOutAsidePane' });

const props = withDefaults(
  defineProps<{
    addDisabled?: boolean;
    /** 婧愯嵂搴撲笅鎷?*/
    cabinetListOptions: Record<string, unknown>[];
    orders: Record<string, unknown>[];
    /** 鐩殑鑽埧涓嬫媺 */
    pharmacyListOptions: Record<string, unknown>[];
    practitionerOption?: ApiOptionItem[];
    /** 鑽夌鍗＄墖銆屽簱鎴裤€嶄竴琛岋細婧愯嵂搴撯啋鐩殑鑽埧锛堜笌杩涜揣鍗曞崱鐗囧簱鎴胯涔夊榻愶級 */
    resolveQueueWarehouseLine?: (row: Record<string, unknown>) => string | undefined;
    selectedOrder?: null | Record<string, unknown>;
  }>(),
  {
    addDisabled: false,
    pharmacyListOptions: () => [],
  },
);

const mergedCabinetOptionsForQueue = computed(() => [
  ...props.cabinetListOptions,
  ...props.pharmacyListOptions,
]);

const emit = defineEmits<{
  add: [];
  search: [];
  select: [row: Record<string, unknown>];
}>();

const sourceLocationId = defineModel<number | string | undefined>('sourceLocationId');
const purposeLocationId = defineModel<number | string | undefined>('purposeLocationId');
const locationStoreId = defineModel<number | string | undefined>('locationStoreId');
/** @deprecated 杩囨浮锛氭棤 locationStoreId 鏃剁埗绾у彲缁х画缁戝畾 */

/** 渚ф爮璐т綅涓嬫媺鎵€灞炲簱鎴匡細浼樺厛鍏蜂綋婧愯嵂搴擄紝鍚﹀垯鐩殑鑽埧 */
const asideStoreFilterWarehouseId = computed(() => {
  if (isSpecificInventoryLocationId(sourceLocationId.value)) {
    return sourceLocationId.value;
  }
  if (isSpecificInventoryLocationId(purposeLocationId.value)) {
    return purposeLocationId.value;
  }
  return undefined;
});
const keyword = defineModel<string>('keyword', { default: '' });
const dateRange = defineModel<[string, string] | null>('dateRange', { default: null });

dayjs.extend(isoWeek);

const rangeShortcuts = [
  {
    text: '浠婂ぉ',
    value: () => {
      const d = dayjs();
      return [d.toDate(), d.toDate()];
    },
  },
  {
    text: '鏄ㄥぉ',
    value: () => {
      const d = dayjs().subtract(1, 'day');
      return [d.toDate(), d.toDate()];
    },
  },
  {
    text: '鏈懆',
    value: () => [dayjs().startOf('isoWeek').toDate(), dayjs().endOf('isoWeek').toDate()],
  },
  {
    text: '鏈湀',
    value: () => [dayjs().startOf('month').toDate(), dayjs().endOf('month').toDate()],
  },
  {
    text: '近三月',
    value: () => [
      dayjs().subtract(2, 'month').startOf('month').toDate(),
      dayjs().endOf('day').toDate(),
    ],
  },
];

const isRefreshing = ref(false);

function cabinetOptionValue(item: Record<string, unknown>): number | string {
  const v = item.id ?? item.value;
  if (typeof v === 'number' || typeof v === 'string') return v;
  return String(v ?? '');
}

/** 婧愯嵂搴撴垨鐩殑鑽埧鍙樻洿锛氶€氱煡鐖剁骇鍒锋柊鍒楄〃銆?*/
function handleLocationFiltersChange() {
  emit('search');
}

/** 鍏抽敭瀛楁绱㈡垨鍥炶溅锛氳Е鍙戝垪琛ㄥ埛鏂般€?*/
function handleSearchEmit() {
  emit('search');
}

/** 鏃ユ湡鑼冨洿鍙樻洿锛氳Е鍙戝垪琛ㄥ埛鏂般€?*/
function handleDateRangeChange() {
  emit('search');
}

/** 鍒锋柊鎸夐挳锛氳Е鍙戝垪琛ㄥ埛鏂板苟鐭殏鏃嬭浆鍥炬爣銆?*/
function handleRefreshClick() {
  isRefreshing.value = true;
  emit('search');
  setTimeout(() => {
    isRefreshing.value = false;
  }, 500);
}

/** 鍗＄墖鐐瑰嚮锛氬垏鎹㈠綋鍓嶅崟鎹苟鑱旀煡鏄庣粏銆?*/
function handleQueueSelect(row: Record<string, unknown>) {
  emit('select', row);
}

/** 搴曢儴绌虹櫧鏂板鍑哄簱鍗曘€?*/
function handleAdd() {
  emit('add');
}
</script>

<template>
  <InvAsideShell class="stock-out-aside-pane">
    <template #header>
      <div class="flex flex-col gap-1.5">
        <SectionTitle title="历史出库单" />
        <ElInput
          v-model="keyword"
          placeholder="单据号检索"
          clearable
          class="w-full"
          @keyup.enter="handleSearchEmit"
          @clear="handleSearchEmit"
        >
          <template #prefix>
            <Search class="h-4 w-4 text-[var(--el-text-color-secondary)]" />
          </template>
        </ElInput>
        <div class="stock-out-daterange-wrap w-full min-w-0">
          <ElDatePicker
            v-model="dateRange"
            class="w-full"
            type="daterange"
            unlink-panels
            range-separator="至"
            start-placeholder="开始"
            end-placeholder="结束"
            format="YYYY-MM-DD"
            value-format="YYYY-MM-DD"
            :shortcuts="rangeShortcuts"
            @change="handleDateRangeChange"
          />
        </div>
        <div class="flex min-w-0 items-center gap-2">
          <ElSelect
            v-model="sourceLocationId"
            class="min-w-0 flex-1"
            placeholder="全部库房"
            clearable
            filterable
            @change="handleLocationFiltersChange"
          >
            <ElOption
              v-for="item in cabinetListOptions"
              :key="String(item.id ?? item.value)"
              :label="String(item.name ?? item.label ?? '')"
              :value="cabinetOptionValue(item)"
            />
          </ElSelect>
          <ElButton type="default" class="shrink-0 !px-2" @click="handleRefreshClick">
            <RotateCw class="h-4 w-4" :class="{ 'animate-spin': isRefreshing }" />
          </ElButton>
        </div>
        <ElSelect
          v-model="purposeLocationId"
          class="w-full"
          placeholder="全部药房"
          clearable
          filterable
          @change="handleLocationFiltersChange"
        >
          <ElOption
            v-for="item in pharmacyListOptions"
            :key="String(item.id ?? item.value)"
            :label="String(item.name ?? item.label ?? '')"
            :value="cabinetOptionValue(item)"
          />
        </ElSelect>
        <InvAsideLocationStoreFilter
          v-model:location-store-id="locationStoreId"
          :warehouse-location-id="asideStoreFilterWarehouseId"
          @change="handleLocationFiltersChange"
        />
      </div>
    </template>

    <template #queue>
      <InvQueueCards
        :cabinet-list-options="mergedCabinetOptionsForQueue"
        :location-context-id="sourceLocationId"
        :orders="orders"
        :practitioner-option="practitionerOption"
        :resolve-warehouse-line="resolveQueueWarehouseLine"
        :selected-order="selectedOrder"
        :show-supplier="false"
        empty-description="暂无出库单"
        empty-add-label="新增出库单"
        @add="handleAdd"
        @select="handleQueueSelect"
      />
    </template>

    <template #footer>
      <InvPrimaryBtn label="新增出库单" :disabled="addDisabled" @click="handleAdd" />
    </template>
  </InvAsideShell>
</template>

<style scoped lang="scss">
.stock-out-daterange-wrap :deep(.el-date-editor.el-date-editor--daterange) {
  width: 100%;
  max-width: 100%;
  --el-date-editor-daterange-width: 100%;
}
</style>
