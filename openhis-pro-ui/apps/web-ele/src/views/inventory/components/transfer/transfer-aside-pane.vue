<!--
  调拨单左侧：历史单据检索 + 卡片队列；调出可新增，调入壳单传 showAdd=false。
-->
<script setup lang="ts">
import { ref } from 'vue';

import { RotateCw, Search } from '@zxplat/icons';

import InvAsideLocationStoreFilter from '@inventory/components/inv-aside-location-store-filter.vue';
import InvAsideShell from '@inventory/components/inv-aside-shell.vue';
import InvPrimaryBtn from '@inventory/components/inv-primary-btn.vue';
import InvQueueCards from '@inventory/components/inv-queue-cards.vue';
import dayjs from 'dayjs';
import isoWeek from 'dayjs/plugin/isoWeek';
import { ElButton, ElDatePicker, ElInput, ElOption, ElSelect } from 'element-plus';

import SectionTitle from '#/components/layouts/section-title.vue';

defineOptions({ name: 'InventoryTransferAsidePane' });

withDefaults(
  defineProps<{
    addDisabled?: boolean;
    cabinetListOptions: Record<string, unknown>[];
    filterLocationLabel?: string;
    orders: Record<string, unknown>[];
    queueTitle?: string;
    selectedOrder?: null | Record<string, unknown>;
    /** 是否展示底栏/空态「新增」；只读调入壳单应为 false */
    showAdd?: boolean;
  }>(),
  {
    addDisabled: false,
    filterLocationLabel: '库房',
    queueTitle: '历史调拨单',
    showAdd: true,
  },
);

const emit = defineEmits<{
  add: [];
  search: [];
  select: [row: Record<string, unknown>];
}>();

const filterLocationId = defineModel<number | string | undefined>('filterLocationId');
const locationStoreId = defineModel<number | string | undefined>('locationStoreId');
const keyword = defineModel<string>('keyword', { default: '' });
const dateRange = defineModel<[string, string] | null>('dateRange', { default: null });

dayjs.extend(isoWeek);

const rangeShortcuts = [
  {
    text: '今天',
    value: () => {
      const d = dayjs();
      return [d.toDate(), d.toDate()];
    },
  },
  {
    text: '昨天',
    value: () => {
      const d = dayjs().subtract(1, 'day');
      return [d.toDate(), d.toDate()];
    },
  },
  {
    text: '本周',
    value: () => [dayjs().startOf('isoWeek').toDate(), dayjs().endOf('isoWeek').toDate()],
  },
  {
    text: '本月',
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

function handleRefreshClick() {
  isRefreshing.value = true;
  emit('search');
  setTimeout(() => {
    isRefreshing.value = false;
  }, 500);
}
</script>

<template>
  <InvAsideShell class="transfer-aside-pane">
    <template #header>
      <div class="flex flex-col gap-1.5">
        <SectionTitle :title="queueTitle" />
        <ElInput
          v-model="keyword"
          placeholder="单据号检索"
          clearable
          class="w-full"
          @keyup.enter="emit('search')"
          @clear="emit('search')"
        >
          <template #prefix>
            <Search class="h-4 w-4 text-[var(--el-text-color-secondary)]" />
          </template>
        </ElInput>
        <div class="transfer-daterange-wrap w-full min-w-0">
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
            @change="emit('search')"
          />
        </div>
        <div class="flex min-w-0 items-center gap-2">
          <ElSelect
            v-model="filterLocationId"
            class="min-w-0 flex-1"
            :placeholder="`请选择${filterLocationLabel}`"
            clearable
            filterable
            @change="emit('search')"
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
          :warehouse-location-id="filterLocationId"
          @change="emit('search')"
        />
      </div>
    </template>

    <template #queue>
      <InvQueueCards
        :cabinet-list-options="cabinetListOptions"
        :location-context-id="filterLocationId"
        :orders="orders"
        :selected-order="selectedOrder"
        :show-empty-add="showAdd"
        :show-supplier="false"
        @add="emit('add')"
        @select="emit('select', $event)"
      />
    </template>

    <template v-if="showAdd" #footer>
      <InvPrimaryBtn label="新增调拨单" :disabled="addDisabled" @click="emit('add')" />
    </template>
  </InvAsideShell>
</template>

<style scoped lang="scss">
.transfer-daterange-wrap :deep(.el-date-editor.el-date-editor--daterange) {
  width: 100%;
  max-width: 100%;
  --el-date-editor-daterange-width: 100%;
}
</style>
