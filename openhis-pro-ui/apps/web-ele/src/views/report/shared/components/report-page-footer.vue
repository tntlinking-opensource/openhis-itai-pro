<script setup lang="ts">
import { computed } from 'vue';

import { ElPagination } from 'element-plus';

export interface ReportSummaryItem {
  label: string;
  value: number | string;
  primary?: boolean;
  prefix?: string;
}

defineOptions({ name: 'ReportPageFooter' });

interface Props {
  summaryItems?: ReportSummaryItem[];
  currentPage: number | string;
  pageSize: number | string;
  /** 接口偶发数字字符串；须 Number 化，否则 EP 分页整段不渲染 */
  total: number | string;
  pageSizes?: number[];
  layout?: string;
}

const props = withDefaults(defineProps<Props>(), {
  summaryItems: () => [],
  pageSizes: () => [10, 20, 50, 100],
  layout: 'sizes, prev, pager, next, jumper',
});

const emit = defineEmits<{
  sizeChange: [size: number];
  currentChange: [page: number];
  'update:currentPage': [page: number];
  'update:pageSize': [size: number];
}>();

/** EP isAbsent：typeof !== 'number' 即视为缺省，整段 return null */
function toSafeCount(raw: unknown, fallback = 0): number {
  const n = Number(raw);
  return Number.isFinite(n) && n >= 0 ? n : fallback;
}

function toSafePage(raw: unknown, fallback = 1): number {
  const n = Math.floor(Number(raw));
  return Number.isFinite(n) && n >= 1 ? n : fallback;
}

const safeTotal = computed(() => toSafeCount(props.total, 0));
const safeCurrentPage = computed(() => toSafePage(props.currentPage, 1));
const safePageSize = computed(() => toSafePage(props.pageSize, 20));

/** 页码变更：同步 v-model 并上抛，避免受控模式下视觉回弹。 */
function onCurrentChange(page: number) {
  emit('update:currentPage', page);
  emit('currentChange', page);
}

/** 每页条数变更：同步 v-model 并上抛。 */
function onSizeChange(size: number) {
  emit('update:pageSize', size);
  emit('sizeChange', size);
}
</script>

<template>
  <footer class="report-list-page__footer">
    <div v-if="summaryItems.length > 0" class="report-list-page__summary">
      <template v-for="(item, index) in summaryItems" :key="`${item.label}-${index}`">
        <div v-if="index > 0" class="report-list-page__summary-divider" />
        <div class="report-list-page__summary-item">
          <span class="report-list-page__summary-label">{{ item.label }}</span>
          <span
            class="report-list-page__summary-value"
            :class="{ 'report-list-page__summary-value--primary': item.primary }"
          >
            {{ item.prefix ?? '' }}{{ item.value }}
          </span>
        </div>
      </template>
    </div>
    <slot />
    <ElPagination
      :current-page="safeCurrentPage"
      :page-size="safePageSize"
      :page-sizes="pageSizes"
      :total="safeTotal"
      :layout="layout"
      @update:current-page="onCurrentChange"
      @update:page-size="onSizeChange"
    />
  </footer>
</template>

<style lang="scss">
@use '../report-list-page.scss';
</style>
