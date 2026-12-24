<script setup lang="ts">
import type { FormItemConfig } from '@zxplat-core/table-layout-ui';

import { ElInput, ElOption, ElSelect } from 'element-plus';

import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'L2FormItemsQuery' });

interface Props {
  formItems: FormItemConfig[];
  queryParams: Record<string, unknown>;
  searching?: boolean;
}

defineProps<Props>();

const emit = defineEmits<{
  search: [];
  reset: [];
}>();

async function handleSelectChange(item: FormItemConfig, value: unknown) {
  if (item.checkBeforeChange && item.onChange) {
    const ok = await item.onChange(value as never);
    if (ok === false) {
      return;
    }
  } else if (item.onChange) {
    await item.onChange(value as never);
  }
  emit('search');
}
</script>

<template>
  <L2QueryBar :searching="searching" @search="emit('search')" @reset="emit('reset')">
    <template v-for="item in formItems" :key="item.prop">
      <L2QueryField v-if="item.type === 'custom'" :label="item.label">
        <slot :name="item.slot || item.prop" :item="item" :query-params="queryParams" />
      </L2QueryField>
      <L2QueryField v-else-if="item.type === 'select'" :label="item.label">
        <ElSelect
          v-model="queryParams[item.prop]"
          :placeholder="item.placeholder || '请选择'"
          :clearable="item.clearable !== false"
          :filterable="item.filterable"
          :multiple="item.multiple"
          :collapse-tags="item.collapseTags"
          :disabled="item.disabled"
          @change="(val) => handleSelectChange(item, val)"
        >
          <ElOption
            v-for="opt in item.options || []"
            :key="String(opt.value)"
            :label="opt.label"
            :value="opt.value"
            :disabled="opt.disabled"
          />
        </ElSelect>
      </L2QueryField>
      <L2QueryField v-else :label="item.label">
        <ElInput
          v-model="queryParams[item.prop]"
          :placeholder="item.placeholder"
          :clearable="item.clearable !== false"
          :disabled="item.disabled"
          @keyup.enter="emit('search')"
        />
      </L2QueryField>
    </template>
  </L2QueryBar>
</template>