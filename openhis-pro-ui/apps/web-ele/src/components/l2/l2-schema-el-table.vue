<script setup lang="ts">
import type { TableColumn } from '@zxplat-core/table-layout-ui';

import { useSlots } from 'vue';

import { ElTable, ElTableColumn } from 'element-plus';

import { formatSchemaTableCell } from '#/utils/table/schema-table-cell';

defineOptions({ name: 'L2SchemaElTable' });

interface Props {
  columns: TableColumn[];
  data?: Record<string, unknown>[];
  loading?: boolean;
  height?: number | string;
  maxHeight?: number | string;
  rowKey?: ((row: Record<string, unknown>) => string) | string;
  stripe?: boolean;
  border?: boolean;
  highlightCurrentRow?: boolean;
  emptyText?: string;
  rowClassName?: (params: { row: Record<string, unknown>; rowIndex: number }) => string;
}

withDefaults(defineProps<Props>(), {
  data: () => [],
  loading: false,
  stripe: true,
  border: true,
  highlightCurrentRow: false,
  emptyText: '暂无数据',
});

const emit = defineEmits<{
  'row-click': [row: Record<string, unknown>, column: unknown, event: Event];
  'selection-change': [rows: Record<string, unknown>[]];
  'current-change': [row: Record<string, unknown> | undefined];
}>();

const slots = useSlots();

function columnKey(col: TableColumn, index: number): string {
  return String(col.prop ?? col.slot ?? col.type ?? col.label ?? index);
}

function resolveSlotName(col: TableColumn): string {
  return String(col.slot || col.prop || '');
}

const headerCellStyle = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
};

const cellStyle = { borderColor: '#b0b5bf' };
</script>

<template>
  <ElTable
    v-loading="loading"
    class="h-full w-full"
    :data="data"
    :height="height"
    :max-height="maxHeight"
    :row-key="rowKey"
    :stripe="stripe"
    :border="border"
    :highlight-current-row="highlightCurrentRow"
    :row-class-name="rowClassName"
    :empty-text="emptyText"
    :header-cell-style="headerCellStyle"
    :cell-style="cellStyle"
    @row-click="(row, column, event) => emit('row-click', row, column, event)"
    @selection-change="(rows) => emit('selection-change', rows)"
    @current-change="(row) => emit('current-change', row)"
  >
    <template v-for="(col, index) in columns" :key="columnKey(col, index)">
      <ElTableColumn
        v-if="col.type === 'selection'"
        type="selection"
        :width="col.width ?? 50"
        :align="col.align ?? 'center'"
        :header-align="col.headerAlign ?? col.align ?? 'center'"
        :selectable="col.selectable"
        :fixed="col.fixed === true ? 'left' : col.fixed"
      />
      <ElTableColumn
        v-else-if="col.type === 'index'"
        type="index"
        :label="col.label ?? '序号'"
        :width="col.width ?? 56"
        :align="col.align ?? 'center'"
        :header-align="col.headerAlign ?? col.align ?? 'center'"
      />
      <ElTableColumn
        v-else
        :prop="col.prop"
        :label="col.label"
        :width="col.width"
        :min-width="col.minWidth"
        :align="col.align ?? 'center'"
        :header-align="col.headerAlign ?? col.align ?? 'center'"
        :fixed="col.fixed === true ? 'left' : col.fixed"
        :show-overflow-tooltip="col.showOverflowTooltip !== false"
      >
        <template #default="scope">
          <slot
            v-if="resolveSlotName(col) && slots[resolveSlotName(col)]"
            :name="resolveSlotName(col)"
            :row="scope.row"
            :column="scope.column"
            :$index="scope.$index"
          />
          <span v-else>{{
            formatSchemaTableCell(scope.row as Record<string, unknown>, col, scope.$index)
          }}</span>
        </template>
      </ElTableColumn>
    </template>
  </ElTable>
</template>