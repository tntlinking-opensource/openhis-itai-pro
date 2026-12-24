<script lang="ts" setup>
/**
 * UI 样式典型 · L4 行内编辑（取药科室配置）。
 * 复用真实服务位置页；L4 皮叠在规则明细表上。
 */
import RealPage from '#/views/basic/servicelocation/index.vue';

import './l4-dispense-dept-config-demo.css';

defineOptions({ name: 'DemoUiSpecL4DispenseDeptConfigPage' });
</script>

<template>
  <div class="demo-ui-spec-l4-dispense">
    <RealPage />
  </div>
</template>
