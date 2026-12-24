<!--
  库房关联单据选择弹窗：L2ListShell + ElTable。
-->
<script setup lang="ts">
import type { FormItemConfig, TableColumn } from '@zxplat-core/table-layout-ui';
import type { ApiOptionItem } from '#/types/api-response';

import { computed, useSlots, watch } from 'vue';

import AppDialog from '#/components/app-dialog.vue';
import L2FormItemsQuery from '#/components/l2/l2-form-items-query.vue';
import L2SchemaElTable from '#/components/l2/l2-schema-el-table.vue';
import {
  resolveInvDocLinkPickerAmount,
  resolveInvDocLinkPickerCreator,
  resolveInvDocLinkPickerWarehouse,
} from '#/utils/inventory/inv-doc-link-picker-display';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';

defineOptions({ name: 'InvDocLinkPickerDialog' });

interface Props {
  title: string;
  width?: string;
  tableData: Record<string, unknown>[];
  loading?: boolean;
  total?: number;
  queryParams: {
    pageNo: number;
    pageSize: number;
    keyword?: string;
    [key: string]: unknown;
  };
  tableColumns: TableColumn[];
  /** 覆盖默认「关键字」单项；传入时由调用方自行配置查询表单项 */
  formItems?: FormItemConfig[];
  /** 库位选项（用于列表「库房/药房」列 id→名称解析） */
  locationOptions?: Record<string, unknown>[];
  /** 制单人选项（applicantId/practitionerId 回落解析） */
  practitionerOptions?: ApiOptionItem[];
  keywordPlaceholder?: string;
  maxHeight?: number | string;
}

const props = withDefaults(defineProps<Props>(), {
  width: '1280px',
  loading: false,
  total: 0,
  formItems: undefined,
  locationOptions: () => [],
  practitionerOptions: () => [],
  keywordPlaceholder: '单号/关键字',
  maxHeight: 480,
});

const visible = defineModel<boolean>({ default: false });

const slots = useSlots();

const forwardedSlotNames = computed(() =>
  Object.keys(slots).filter(
    (name) =>
      name !== 'linkPickerCreator' && name !== 'linkPickerAmount' && name !== 'linkPickerWarehouse',
  ),
);

const emit = defineEmits<{
  opened: [];
  query: [params: Record<string, unknown>];
  reset: [];
  pagination: [pagination: { limit: number; page: number }];
  select: [row: Record<string, unknown>];
}>();

const formItems = computed<FormItemConfig[]>(() => {
  if (props.formItems?.length) {
    return props.formItems;
  }
  return [
    {
      label: '关键字',
      prop: 'keyword',
      type: 'input',
      placeholder: props.keywordPlaceholder,
    },
  ];
});

/** 查询区与列表共用同一 queryParams 引用，避免弹窗内状态分叉 */
const localQueryParams = computed(() => props.queryParams);

function handleSearch() {
  emit('query', { ...props.queryParams });
}

/** 顶部查询 */
function handleQueryFromBar() {
  handleSearch();
}

/** 重置查询 */
function handleReset() {
  emit('reset');
}

/** 分页切换 */
function handlePagination(pagination: { limit: number; page: number }) {
  emit('pagination', pagination);
}

/** 点击行选中 */
function handleRowClick(row: Record<string, unknown>) {
  emit('select', row);
}

function formatLinkPickerCreator(row: unknown) {
  return resolveInvDocLinkPickerCreator(row as Record<string, unknown>, props.practitionerOptions);
}

function formatLinkPickerAmount(row: unknown) {
  return resolveInvDocLinkPickerAmount(row as Record<string, unknown>);
}

function formatLinkPickerWarehouse(row: unknown) {
  return resolveInvDocLinkPickerWarehouse(row as Record<string, unknown>, props.locationOptions);
}

watch(
  () => visible.value,
  (open) => {
    if (open) {
      emit('opened');
    }
  },
);
</script>

<template>
  <AppDialog v-model="visible" :title="title" :width="width" destroy-on-close top="5vh">
    <div class="inv-doc-link-picker-dialog">
      <L2ListShell
        :total="total"
        :page-no="localQueryParams.pageNo"
        :page-size="localQueryParams.pageSize"
        :page-sizes="[10, 20, 50]"
        @pagination="handlePagination"
      >
        <template #query>
          <L2FormItemsQuery
            :form-items="formItems"
            :query-params="localQueryParams"
            :searching="loading"
            @search="handleQueryFromBar"
            @reset="handleReset"
          />
        </template>

        <L2SchemaElTable
          :data="tableData"
          :loading="loading"
          :columns="tableColumns"
          :max-height="maxHeight"
          row-key="id"
          highlight-current-row
          @row-click="handleRowClick"
        >
          <template #linkPickerCreator="{ row }">
            <slot v-if="$slots.linkPickerCreator" name="linkPickerCreator" :row="row" />
            <span v-else>{{ formatLinkPickerCreator(row) }}</span>
          </template>
          <template #linkPickerAmount="{ row }">
            <slot v-if="$slots.linkPickerAmount" name="linkPickerAmount" :row="row" />
            <span v-else>{{ formatLinkPickerAmount(row) }}</span>
          </template>
          <template #linkPickerWarehouse="{ row }">
            <slot v-if="$slots.linkPickerWarehouse" name="linkPickerWarehouse" :row="row" />
            <span v-else>{{ formatLinkPickerWarehouse(row) }}</span>
          </template>
          <template v-for="name in forwardedSlotNames" :key="name" #[name]="slotData">
            <slot :name="name" v-bind="slotData ?? {}" />
          </template>
        </L2SchemaElTable>
      </L2ListShell>
    </div>
  </AppDialog>
</template>

<style scoped lang="scss">
.inv-doc-link-picker-dialog {
  min-height: 520px;
  height: min(70vh, 640px);
  display: flex;
  flex-direction: column;
}

.inv-doc-link-picker-dialog :deep(.l2-list-shell) {
  height: 100%;
  min-height: 0;
}
</style>