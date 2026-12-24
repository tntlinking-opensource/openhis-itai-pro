<script lang="ts" setup>
import { computed } from 'vue';

import { ElPagination } from 'element-plus';

import './l2-list.css';

defineOptions({ name: 'L2ListShell' });

interface Props {
  /**
   * 总条数。接口偶发数字字符串；须在壳内 Number 化，
   * 否则 ElPagination（EP isAbsent）会整段 return null，只剩「共 N 页」。
   */
  total?: number | string;
  /** 当前页（从 1 开始） */
  pageNo?: number | string;
  /** 每页条数 */
  pageSize?: number | string;
  /** 每页条数选项 */
  pageSizes?: number[];
  /** 是否展示底部分页 */
  showPagination?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  total: 0,
  pageNo: 1,
  pageSize: 20,
  pageSizes: () => [10, 20, 50],
  showPagination: true,
});

const emit = defineEmits<{
  pagination: [payload: { page: number; limit: number }];
}>();

/** EP 要求 typeof === 'number'；字符串 total 会导致分页控件消失 */
function toSafeCount(raw: unknown, fallback = 0): number {
  const n = Number(raw);
  return Number.isFinite(n) && n >= 0 ? n : fallback;
}

function toSafePage(raw: unknown, fallback = 1): number {
  const n = Math.floor(Number(raw));
  return Number.isFinite(n) && n >= 1 ? n : fallback;
}

const safeTotal = computed(() => toSafeCount(props.total, 0));
const safePageNo = computed(() => toSafePage(props.pageNo, 1));
const safePageSize = computed(() => toSafePage(props.pageSize, 20));

/** 总页数文案 */
const pageCountText = computed(() => {
  const size = Math.max(1, safePageSize.value);
  const pages = Math.max(1, Math.ceil(safeTotal.value / size));
  return `共 ${pages} 页`;
});

/** 页码或条数变更 */
function handlePageChange(page: number) {
  emit('pagination', { page, limit: safePageSize.value });
}

/** 每页条数变更：回第一页 */
function handleSizeChange(limit: number) {
  emit('pagination', { page: 1, limit });
}
</script>

<template>
  <div class="l2-list-shell">
    <div v-if="$slots.query" class="l2-list-shell__query">
      <slot name="query"></slot>
    </div>
    <div v-if="$slots.toolbar" class="l2-list-shell__toolbar">
      <slot name="toolbar"></slot>
    </div>
    <div class="l2-list-shell__table">
      <slot></slot>
    </div>
    <div v-if="showPagination" class="l2-list-shell__pager">
      <div class="l2-list-shell__pager-total">共 {{ safeTotal }} 条</div>
      <div class="l2-list-shell__pager-ops">
        <span class="l2-list-shell__pager-pages">{{ pageCountText }}</span>
        <ElPagination
          :current-page="safePageNo"
          :page-size="safePageSize"
          :page-sizes="pageSizes"
          :total="safeTotal"
          layout="sizes, prev, pager, next, jumper"
          @update:current-page="handlePageChange"
          @update:page-size="handleSizeChange"
        />
      </div>
    </div>
  </div>
</template>
