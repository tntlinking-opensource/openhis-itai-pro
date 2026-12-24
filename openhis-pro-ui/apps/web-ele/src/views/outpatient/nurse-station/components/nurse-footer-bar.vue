<script setup lang="ts">
import { ElButton } from 'element-plus';

import SectionTitle from '#/components/layouts/section-title.vue';

defineOptions({
  name: 'NurseFooterBar',
});

withDefaults(defineProps<Props>(), {
  selectedExecuteCount: 0,
  selectedSupplyCount: 0,
  totalPendingCount: 0,
  totalSelectedCount: 0,
  canExecuteSelected: false,
});

const emit = defineEmits<{
  clear: [];
  execute: [];
}>();

interface Props {
  selectedExecuteCount?: number;
  selectedSupplyCount?: number;
  totalPendingCount?: number;
  totalSelectedCount?: number;
  canExecuteSelected?: boolean;
}
</script>

<template>
  <div class="flex w-full min-w-0 flex-wrap items-center justify-between gap-2">
    <div class="text-text-sub min-w-0 flex-1">
      <SectionTitle title="已选项汇总" />
      <div class="mt-1 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-sm">
        <span>
          处置
          <strong class="text-primary">{{ selectedExecuteCount }}</strong>
          项
        </span>
        <span class="text-[var(--el-border-color)]">|</span>
        <span>
          耗材
          <strong class="text-primary">{{ selectedSupplyCount }}</strong>
          项
        </span>
        <span class="text-[var(--el-border-color)]">|</span>
        <span class="text-xs text-[var(--el-text-color-secondary)]">
          当前待处理共 {{ totalPendingCount }} 项
        </span>
      </div>
    </div>
    <div class="flex flex-wrap items-center gap-1.5">
      <ElButton :disabled="!canExecuteSelected" @click="emit('clear')">一键清空</ElButton>
      <ElButton
        type="primary"
        size="default"
        :disabled="!canExecuteSelected"
        @click="emit('execute')"
      >
        批量执行（{{ totalSelectedCount }}）
      </ElButton>
    </div>
  </div>
</template>
