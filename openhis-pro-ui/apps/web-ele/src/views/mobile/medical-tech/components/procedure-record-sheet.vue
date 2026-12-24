<script setup lang="ts">
import type { MedicalTechProcedureRecordDto } from '#/api/medical-tech/medical-tech-execution.types';

import { ElDrawer, ElEmpty, ElPagination } from 'element-plus';

defineOptions({ name: 'MobileProcedureRecordSheet' });

withDefaults(
  defineProps<{
    loading?: boolean;
    modelValue: boolean;
    pageNo?: number;
    pageSize?: number;
    rows?: MedicalTechProcedureRecordDto[];
    total?: number;
  }>(),
  {
    loading: false,
    pageNo: 1,
    pageSize: 20,
    rows: () => [],
    total: 0,
  },
);

const emit = defineEmits<{
  'update:modelValue': [open: boolean];
  pageChange: [page: number];
}>();
</script>

<template>
  <ElDrawer
    :model-value="modelValue"
    direction="btt"
    size="70%"
    title="执行记录"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div v-loading="loading" class="m-mt-record-list">
      <ElEmpty v-if="!loading && rows.length === 0" description="暂无执行记录" />
      <div v-for="item in rows" :key="item.procedureId" class="m-mt-record-item">
        <div class="m-mt-record-item__title">
          {{ item.orderItemDisplayName || item.requestId || '执行项' }}
        </div>
        <div class="m-mt-record-item__meta">
          <template v-if="item.actionDisplayText">{{ item.actionDisplayText }}</template>
          <template v-if="item.actionDisplayText && item.operatorDisplayName"> · </template>
          <template v-if="item.operatorDisplayName">{{ item.operatorDisplayName }}</template>
        </div>
        <div v-if="item.recordedTime" class="m-mt-record-item__meta">
          {{ item.recordedTime }}
        </div>
      </div>
      <ElPagination
        v-if="total > pageSize"
        background
        layout="prev, pager, next"
        :current-page="pageNo"
        :page-size="pageSize"
        :total="total"
        @current-change="emit('pageChange', $event)"
      />
    </div>
  </ElDrawer>
</template>
