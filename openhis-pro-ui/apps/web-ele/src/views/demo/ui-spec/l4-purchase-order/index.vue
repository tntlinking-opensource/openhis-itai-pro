<script lang="ts" setup>
/**
 * UI 样式典型 · L4 行内编辑（药库订货单真实页）。
 * 整页仍用真实订货工作站，便于看实际效果；L4 皮仅叠在明细表区域（见同目录 css）。
 * 菜单仅由库配置挂载，前端不静态挂菜单。
 */
import RealPage from '#/views/inventory/warehouse/purchase-order/index.vue';

import './l4-purchase-order-demo.css';

defineOptions({ name: 'DemoUiSpecL4PurchaseOrderPage' });
</script>

<template>
  <div class="demo-ui-spec-l4-po">
    <RealPage />
  </div>
</template>
