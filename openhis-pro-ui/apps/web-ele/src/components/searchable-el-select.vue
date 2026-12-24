<script lang="ts" setup>
/**
 * 可按名称/编号/拼音/五笔过滤的 ElSelect（透传常见 props）。
 * 供库存网格 InventoryPersistElSelect 与页面表头供应商下拉复用。
 */
import type { SelectOptionKeywordFields } from '#/utils/select-option-keyword';

import { computed, ref, watch } from 'vue';

import { matchSelectOptionKeyword } from '#/utils/select-option-keyword';

const props = withDefaults(
  defineProps<{
    clearable?: boolean;
    disabled?: boolean;
    filterable?: boolean;
    modelValue?: null | number | string;
    options?: SelectOptionKeywordFields[];
    placeholder?: string;
  }>(),
  {
    clearable: false,
    disabled: false,
    filterable: true,
    modelValue: undefined,
    options: () => [],
    placeholder: undefined,
  },
);

const emit = defineEmits<{
  'update:modelValue': [value: null | number | string | undefined];
}>();

const keyword = ref('');

const displayedOptions = computed(() => {
  const list = props.options ?? [];
  if (!props.filterable || !String(keyword.value ?? '').trim()) {
    return list;
  }
  return list.filter((item) => matchSelectOptionKeyword(item, keyword.value));
});

watch(
  () => props.options,
  () => {
    // 选项源切换时清空过滤，避免残留关键字导致空列表
    keyword.value = '';
  },
);

function onFilter(query: string) {
  keyword.value = query ?? '';
}

function onVisibleChange(open: boolean) {
  if (!open) {
    keyword.value = '';
  }
}
</script>

<template>
  <ElSelect
    class="w-full"
    :model-value="modelValue"
    :filterable="filterable"
    :clearable="clearable"
    :disabled="disabled"
    :placeholder="placeholder"
    :filter-method="filterable ? onFilter : undefined"
    @update:model-value="emit('update:modelValue', $event)"
    @visible-change="onVisibleChange"
  >
    <ElOption
      v-for="opt in displayedOptions"
      :key="String(opt.value)"
      :label="String(opt.label ?? '')"
      :value="opt.value as string | number"
    />
  </ElSelect>
</template>
