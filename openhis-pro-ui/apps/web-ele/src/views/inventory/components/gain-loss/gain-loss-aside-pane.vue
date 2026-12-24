<!--
  损益单左侧：历史单据检索 + 卡片队列 + 新增（与盘点侧栏同构）。
-->
<script setup lang="ts">
import type { ApiOptionItem } from '#/types/api-response';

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

defineOptions({ name: 'InventoryGainLossAsidePane' });

withDefaults(
  defineProps<{
    addDisabled?: boolean;
    addLabel?: string;
    cabinetListOptions: Record<string, unknown>[];
    emptyAddLabel?: string;
    emptyDescription?: string;
    locationLabel?: string;
    orders: Record<string, unknown>[];
    practitionerOption?: ApiOptionItem[];
    queueTitle?: string;
    selectedOrder?: null | Record<string, unknown>;
    /** 是否展示底栏新增按钮；纯上游拉取页可关，入口放右侧 */
    showFooterAdd?: boolean;
    /** 空态是否展示新增按钮 */
    showEmptyAdd?: boolean;
  }>(),
  {
    addDisabled: false,
    addLabel: '新增损益单',
    emptyAddLabel: '新增单据',
    emptyDescription: '暂无单据',
    locationLabel: '损益库房',
    practitionerOption: () => [],
    queueTitle: '历史损益单',
    showEmptyAdd: true,
    showFooterAdd: true,
  },
);

const emit = defineEmits<{
  add: [];
  search: [];
  select: [row: Record<string, unknown>];
}>();

const locationId = defineModel<number | string | undefined>('locationId');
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

function handleLocationFiltersChange() {
  emit('search');
}

function handleSearchEmit() {
  emit('search');
}

function handleDateRangeChange() {
  emit('search');
}

function handleRefreshClick() {
  isRefreshing.value = true;
  emit('search');
  setTimeout(() => {
    isRefreshing.value = false;
  }, 500);
}

function handleQueueSelect(row: Record<string, unknown>) {
  emit('select', row);
}

function handleAdd() {
  emit('add');
}
</script>

<template>
  <InvAsideShell class="gain-loss-aside-pane">
    <template #header>
      <div class="flex flex-col gap-1.5">
        <SectionTitle :title="queueTitle" />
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
        <div class="gain-loss-daterange-wrap w-full min-w-0">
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
            v-model="locationId"
            class="min-w-0 flex-1"
            :placeholder="`请选择${locationLabel}`"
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
          :warehouse-location-id="locationId"
          @change="handleSearchEmit"
        />
      </div>
    </template>

    <template #queue>
      <InvQueueCards
        :cabinet-list-options="cabinetListOptions"
        :location-context-id="locationId"
        :orders="orders"
        :practitioner-option="practitionerOption"
        :selected-order="selectedOrder"
        :show-supplier="false"
        :empty-add-label="emptyAddLabel"
        :empty-description="emptyDescription"
        :show-empty-add="showEmptyAdd"
        @add="handleAdd"
        @select="handleQueueSelect"
      />
    </template>

    <template v-if="showFooterAdd" #footer>
      <InvPrimaryBtn :label="addLabel" :disabled="addDisabled" @click="handleAdd" />
    </template>
  </InvAsideShell>
</template>

<style scoped lang="scss">
.gain-loss-daterange-wrap :deep(.el-date-editor.el-date-editor--daterange) {
  width: 100%;
  max-width: 100%;
  --el-date-editor-daterange-width: 100%;
}
</style>
