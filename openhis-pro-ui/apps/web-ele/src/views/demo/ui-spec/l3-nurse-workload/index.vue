<script lang="ts" setup>
/**
 * UI 样式典型 · L3 报表（护士工作量）。
 * 复用真实业务页与接口；菜单仅由库配置挂载，前端不静态挂菜单。
 */
import RealPage from '#/views/report/nurse-workload/index.vue';

defineOptions({ name: 'DemoUiSpecL3NurseWorkloadPage' });
</script>

<template>
  <RealPage />
</template>
