<script lang="ts" setup>
/**
 * UI 样式典型 · L1b 偏展示查询（门诊挂号明细报表）。
 * L1 细皮仍待定；先复用真实报表页（当前实现贴近 L3 报表壳）。
 */
import RealPage from '#/views/report/outpatient-registration-detail/index.vue';

defineOptions({ name: 'DemoUiSpecL1RegistrationDetailPage' });
</script>

<template>
  <RealPage />
</template>
