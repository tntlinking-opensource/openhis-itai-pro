<script setup lang="ts">
import GainLossAsidePane from '@inventory/components/gain-loss/gain-loss-aside-pane.vue';

defineOptions({ name: 'InventoryWarehouseLocationAllocationAsidePane' });
</script>

<template>
  <GainLossAsidePane v-bind="$attrs" />
</template>