<script setup lang="ts">
import type { TableColumn } from '@zxplat-core/table-layout-ui';

import { useSlots } from 'vue';

import { ElTableColumn } from 'element-plus';

import { formatSchemaTableCell } from '#/utils/table/schema-table-cell';

import ReportElTable from './report-el-table.vue';

defineOptions({ name: 'ReportSchemaElTable' });

interface Props {
  columns: TableColumn[];
  data?: Record<string, unknown>[];
  loading?: boolean;
  height?: number | string;
  maxHeight?: number | string;
  rowKey?: ((row: Record<string, unknown>) => string) | string;
}

withDefaults(defineProps<Props>(), {
  data: () => [],
  loading: false,
});

const slots = useSlots();

function columnKey(col: TableColumn, index: number): string {
  return String(col.prop ?? col.slot ?? col.type ?? col.label ?? index);
}

function resolveSlotName(col: TableColumn): string {
  return String(col.slot || col.prop || '');
}
</script>

<template>
  <ReportElTable
    v-loading="loading"
    class="h-full w-full"
    :data="data"
    :height="height"
    :max-height="maxHeight"
    :row-key="rowKey"
  >
    <template v-for="(col, index) in columns" :key="columnKey(col, index)">
      <ElTableColumn
        v-if="col.type === 'index'"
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
  </ReportElTable>
</template>