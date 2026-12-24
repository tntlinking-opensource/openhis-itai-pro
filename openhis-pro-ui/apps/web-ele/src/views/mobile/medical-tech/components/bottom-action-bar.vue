<script setup lang="ts">
import { ElButton } from 'element-plus';

defineOptions({ name: 'MobileBottomActionBar' });

withDefaults(
  defineProps<{
    canCancel?: boolean;
    canExecute?: boolean;
    cancelLoading?: boolean;
    executeCount?: number;
    performLoading?: boolean;
  }>(),
  {
    canCancel: false,
    canExecute: false,
    cancelLoading: false,
    executeCount: 0,
    performLoading: false,
  },
);

const emit = defineEmits<{
  cancel: [];
  perform: [];
  records: [];
}>();
</script>

<template>
  <div class="m-mt-bottom-bar">
    <ElButton class="m-mt-bottom-bar__btn" size="large" @click="emit('records')">
      记录
    </ElButton>
    <ElButton
      class="m-mt-bottom-bar__btn"
      :disabled="!canCancel"
      :loading="cancelLoading"
      size="large"
      @click="emit('cancel')"
    >
      取消
    </ElButton>
    <ElButton
      class="m-mt-bottom-bar__btn"
      :disabled="!canExecute"
      :loading="performLoading"
      size="large"
      type="primary"
      @click="emit('perform')"
    >
      执行{{ executeCount > 0 ? ` (${executeCount})` : '' }}
    </ElButton>
  </div>
</template>
