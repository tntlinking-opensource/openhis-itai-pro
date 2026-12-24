<script lang="ts" setup>
/**
 * UI 样式典型 · L3 报表（药库单据详情）。
 * 复用真实业务页与接口；菜单仅由库配置挂载，前端不静态挂菜单。
 */
import RealPage from '#/views/report/document-detail/warehouse/index.vue';

defineOptions({ name: 'DemoUiSpecL3WarehouseDocumentDetailPage' });
</script>

<template>
  <RealPage />
</template>
