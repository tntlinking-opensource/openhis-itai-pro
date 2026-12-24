<script setup lang="ts">
import type { FilterProps } from '../types/Filter.d';

import { computed, ref } from 'vue';

import { IconifyIcon } from '@zxplat-core/icons';

import FormItem from './FormItem.vue';

defineOptions({
  name: 'Filter',
});

const props = withDefaults(defineProps<FilterProps>(), {
  formItems: () => [],
  show: true,
  showDefaultButtons: true,
  /** 统一标签列宽（约 4 汉字+冒号，如「药品性质」），保证多行对齐 */
  labelWidth: '5.5em',
  showLabelColon: true,
});

const emit = defineEmits<{
  query: [queryParams: Record<string, any>];
  reset: [];
}>();

const queryFormRef = ref<InstanceType<typeof import('element-plus').ElForm> | null>(null);
const isExpanded = ref(true);

const itemsPerRow = 4;

const normalizedFormItems = computed(() =>
  (props.formItems || []).map((item) => ({
    ...item,
    labelSuffix: item.labelSuffix ?? (props.showLabelColon ? '：' : ''),
  })),
);

const needCollapse = computed(() => {
  if (!normalizedFormItems.value || normalizedFormItems.value.length === 0) return false;

  let totalWidth = 0;
  normalizedFormItems.value.forEach((item) => {
    // daterange 已改为单框（快捷在面板内），按 1 格计宽
    totalWidth += item.type === 'custom' ? 2 : 1;
  });

  return totalWidth > itemsPerRow * 2;
});

const displayedFormItems = computed(() => {
  if (!needCollapse.value || isExpanded.value) {
    return normalizedFormItems.value;
  }

  const maxItems = itemsPerRow * 2;
  let count = 0;
  const result: any[] = [];

  for (const item of normalizedFormItems.value) {
    const itemWidth = item.type === 'custom' ? 2 : 1;

    if (count + itemWidth > maxItems) {
      break;
    }

    result.push(item);
    count += itemWidth;
  }

  return result;
});

const toggleExpand = () => {
  isExpanded.value = !isExpanded.value;
};

const handleQuery = () => {
  emit('query', props.queryParams);
};

/**
 * 下拉/日期/单选/Input 清空：先执行业务 onChange，再统一触发查询。
 * 与 style-baseline/08 §5 一致：非 Input 改完即搜，无需再点「搜索」。
 */
const handleItemChange = (item: (typeof normalizedFormItems.value)[number], value: unknown) => {
  if (typeof item.onChange === 'function') {
    void item.onChange(value as never);
  }
  handleQuery();
};

const resetQuery = () => {
  if (queryFormRef.value) {
    queryFormRef.value.resetFields();
  }
  // Note: pageNum reset should be handled by parent component
  emit('reset');
};

defineExpose({
  queryFormRef,
  handleQuery,
  resetQuery,
});
</script>

<template>
  <div
    v-if="show"
    class="table-layout-filter w-full flex-shrink-0"
    :style="{ '--filter-label-width': labelWidth }"
  >
    <el-form
      ref="queryFormRef"
      :model="queryParams"
      :inline="true"
      class="table-layout-filter__form w-full"
      :label-width="labelWidth"
      @submit.prevent="handleQuery"
    >
      <template v-for="item in displayedFormItems" :key="item.prop">
        <FormItem
          :item="item"
          :model-value="queryParams[item.prop]"
          @update:model-value="(value) => (queryParams[item.prop] = value)"
          @change="(value) => handleItemChange(item, value)"
          @enter="handleQuery"
        >
          <template v-for="(_, slotName) in $slots" :key="slotName" #[slotName]="slotProps">
            <slot :name="slotName" v-bind="slotProps"></slot>
          </template>
        </FormItem>
      </template>
      <el-form-item
        v-if="showDefaultButtons"
        label-width="0"
        class="table-layout-filter__actions !ml-0"
      >
        <el-button type="primary" @click="handleQuery">
          <el-icon><IconifyIcon icon="mdi:magnify" /></el-icon>
          <span>搜索</span>
        </el-button>
        <el-button @click="resetQuery">
          <el-icon><IconifyIcon icon="mdi:refresh" /></el-icon>
          <span>重置</span>
        </el-button>
        <el-button v-if="needCollapse" type="text" class="ml-2" @click="toggleExpand">
          {{ isExpanded ? '收起' : '展开' }}
          <el-icon class="el-icon--right">
            <IconifyIcon
              :icon="isExpanded ? 'mdi:chevron-up' : 'mdi:chevron-down'"
              class="transition-transform duration-200 ease-in-out"
            />
          </el-icon>
        </el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<style scoped>
/* 固定 4 列网格：多行标签/控件左右对齐；窄屏降为 2 列 */
.table-layout-filter__form {
  display: grid !important;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px 16px;
  align-items: center;
}

@media (max-width: 1100px) {
  .table-layout-filter__form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.table-layout-filter__form :deep(.el-form-item) {
  display: flex !important;
  align-items: center;
  margin-right: 0 !important;
  margin-bottom: 0 !important;
  width: 100%;
  max-width: 100%;
}

.table-layout-filter__form :deep(.el-form-item__label) {
  box-sizing: border-box;
  width: var(--filter-label-width, 5.5em) !important;
  min-width: var(--filter-label-width, 5.5em) !important;
  max-width: var(--filter-label-width, 5.5em) !important;
  height: var(--form-control-height, 32px);
  padding-top: 0 !important;
  padding-bottom: 0 !important;
  line-height: var(--form-control-height, 32px);
  text-align: right;
  white-space: nowrap;
}

.table-layout-filter__form :deep(.el-form-item__content) {
  flex: 1;
  min-width: 0;
  margin-left: 0 !important;
}

.table-layout-filter__form :deep(.el-form-item__content > .el-input),
.table-layout-filter__form :deep(.el-form-item__content > .el-select),
.table-layout-filter__form :deep(.el-form-item__content > .el-date-editor) {
  width: 100%;
}

/*
 * 搜索/重置跟在筛选项后的下一格起，铺满本行剩余列（规范：与搜索同视觉行）。
 * 勿再用 1 / -1 独占整行，否则仅 1～2 个条件时按钮单独占高、右侧大片留白。
 */
.table-layout-filter__actions {
  grid-column: auto / -1;
  display: inline-flex !important;
  align-items: center;
  justify-content: flex-start;
  width: auto;
  min-width: 0;
}

.table-layout-filter__actions :deep(.el-form-item__label) {
  display: none !important;
  width: 0 !important;
  min-width: 0 !important;
  max-width: 0 !important;
  padding: 0 !important;
  margin: 0 !important;
}

.table-layout-filter__actions :deep(.el-form-item__content) {
  margin-left: 0 !important;
  flex-wrap: nowrap;
  gap: 8px;
}
</style>
