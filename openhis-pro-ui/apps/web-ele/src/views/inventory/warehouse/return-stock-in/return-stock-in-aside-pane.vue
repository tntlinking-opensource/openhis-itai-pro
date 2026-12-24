<!--
  鑽簱閫€璐у叆搴撳崟宸︿晶锛氬巻鍙查€€璐у叆搴撳崟妫€绱?+ 鍗＄墖闃熷垪锛堝彧璇诲３鍗曪紝鏃犳柊澧烇級銆?-->
<script setup lang="ts">
import { ref } from 'vue';

import { RotateCw, Search } from '@zxplat/icons';

import InvAsideLocationStoreFilter from '@inventory/components/inv-aside-location-store-filter.vue';
import InvAsideShell from '@inventory/components/inv-aside-shell.vue';
import InvQueueCards from '@inventory/components/inv-queue-cards.vue';
import dayjs from 'dayjs';
import isoWeek from 'dayjs/plugin/isoWeek';
import { ElButton, ElDatePicker, ElInput, ElOption, ElSelect } from 'element-plus';

import SectionTitle from '#/components/layouts/section-title.vue';

defineOptions({ name: 'InventoryWarehouseReturnStockInAsidePane' });

defineProps<{
  cabinetListOptions: Record<string, unknown>[];
  orders: Record<string, unknown>[];
  selectedOrder?: null | Record<string, unknown>;
}>();

const emit = defineEmits<{
  search: [];
  select: [row: Record<string, unknown>];
}>();

const purposeLocationId = defineModel<number | string | undefined>('purposeLocationId');
const locationStoreId = defineModel<number | string | undefined>('locationStoreId');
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

/** 涓嬫媺 option value */
function cabinetOptionValue(item: Record<string, unknown>): number | string {
  const v = item.id ?? item.value;
  if (typeof v === 'number' || typeof v === 'string') return v;
  return String(v ?? '');
}

/** 鑽簱绛涢€夊彉鏇?鈫?鍒锋柊鍒楄〃 */
function handleLocationFiltersChange() {
  emit('search');
}

/** 鍏抽敭瀛楀洖杞?娓呯┖ 鈫?妫€绱?*/
function handleSearchEmit() {
  emit('search');
}

/** 鏃ユ湡鑼冨洿鍙樻洿 鈫?妫€绱?*/
function handleDateRangeChange() {
  emit('search');
}

/** 鍒锋柊鎸夐挳 */
function handleRefreshClick() {
  isRefreshing.value = true;
  emit('search');
  setTimeout(() => {
    isRefreshing.value = false;
  }, 500);
}

/** 閫変腑闃熷垪鍗＄墖 */
function handleQueueSelect(row: Record<string, unknown>) {
  emit('select', row);
}
</script>

<template>
  <InvAsideShell class="return-stock-in-aside-pane">
    <template #header>
      <div class="flex flex-col gap-1.5">
        <SectionTitle title="历史退货入库单" />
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
        <div class="return-stock-in-daterange-wrap w-full min-w-0">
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
            v-model="purposeLocationId"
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
        <InvAsideLocationStoreFilter
          v-model:location-store-id="locationStoreId"
          :warehouse-location-id="purposeLocationId"
          @change="handleLocationFiltersChange"
        />
      </div>
    </template>

    <template #queue>
      <InvQueueCards
        :cabinet-list-options="cabinetListOptions"
        :location-context-id="purposeLocationId"
        :orders="orders"
        :selected-order="selectedOrder"
        :show-empty-add="false"
        :show-supplier="false"
        @select="handleQueueSelect"
      />
    </template>
  </InvAsideShell>
</template>

<style scoped lang="scss">
.return-stock-in-daterange-wrap :deep(.el-date-editor.el-date-editor--daterange) {
  width: 100%;
  max-width: 100%;
  --el-date-editor-daterange-width: 100%;
}
</style>
