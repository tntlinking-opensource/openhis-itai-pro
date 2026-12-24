<script setup lang="ts">
import LocationAllocationMainPane from '@inventory/components/location-allocation/location-allocation-main-pane.vue';

defineOptions({ name: 'InventoryDepartmentLocationAllocationMainPane' });
</script>

<template>
  <LocationAllocationMainPane v-bind="$attrs" />
</template>