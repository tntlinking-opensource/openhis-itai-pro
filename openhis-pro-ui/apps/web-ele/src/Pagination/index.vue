<script setup lang="ts">
import { computed } from 'vue';

import { scrollTo } from '@/utils/scroll-to';

interface PaginationInfo {
  limit: number;
  page: number;
}

const props = defineProps({
  total: {
    required: true,
    type: [Number, String],
  },
  page: {
    type: [Number, String],
    default: 1,
  },
  limit: {
    type: [Number, String],
    default: 20,
  },
  pageSizes: {
    type: Array,
    default() {
      return [10, 20, 30, 50];
    },
  },
  // 移动端页码按钮的数量端默认值5
  pagerCount: {
    type: Number,
    default: document.body.clientWidth < 992 ? 5 : 7,
  },
  layout: {
    type: String,
    default: 'total, sizes, prev, pager, next, jumper',
  },
  background: {
    type: Boolean,
    default: true,
  },
  autoScroll: {
    type: Boolean,
    default: true,
  },
  hidden: {
    type: Boolean,
    default: false,
  },
});

const emit = defineEmits<{
  pagination: [PaginationInfo];
  'update:limit': [number];
  'update:page': [number];
}>();

/** EP 要求 total/page/limit 为 number，字符串会导致分页整段不渲染 */
function toSafeCount(raw: unknown, fallback = 0): number {
  const n = Number(raw);
  return Number.isFinite(n) && n >= 0 ? n : fallback;
}

function toSafePage(raw: unknown, fallback = 1): number {
  const n = Math.floor(Number(raw));
  return Number.isFinite(n) && n >= 1 ? n : fallback;
}

const safeTotal = computed(() => toSafeCount(props.total, 0));

const currentPage = computed({
  get() {
    return toSafePage(props.page, 1);
  },
  set(val) {
    emit('update:page', val);
  },
});
const pageSize = computed({
  get() {
    return toSafePage(props.limit, 20);
  },
  set(val) {
    emit('update:limit', val);
  },
});
function handleSizeChange(val) {
  if (currentPage.value * val > safeTotal.value) {
    currentPage.value = 1;
  }
  emit('pagination', { page: currentPage.value, limit: val });
  if (props.autoScroll) {
    scrollTo(0, 800);
  }
}
function handleCurrentChange(val) {
  emit('pagination', { page: val, limit: pageSize.value });
  if (props.autoScroll) {
    scrollTo(0, 800);
  }
}
</script>

<template>
  <div :class="{ hidden }" class="pagination-container">
    <el-pagination
      :background="background"
      v-model:current-page="currentPage"
      v-model:page-size="pageSize"
      :layout="layout"
      :page-sizes="pageSizes"
      :pager-count="pagerCount"
      :total="safeTotal"
      @size-change="handleSizeChange"
      @current-change="handleCurrentChange"
    />
  </div>
</template>

<style scoped>
.pagination-container {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  background: #fff;
}

.pagination-container.hidden {
  display: none;
}
</style>
