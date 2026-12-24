<!--
  侧栏库房选定后的可选货位下拉：库房下无 ACTIVE 货位时不展示（与请领单表单同构）。
-->
<script setup lang="ts">
import type { ApiOptionItem } from '#/types/api-response';

import { computed, ref, watch } from 'vue';

import { listActiveWarehouseStoreOptionsApi } from '#/api/basic/warehouse';
import { ElOption, ElSelect } from 'element-plus';

import { INV_ALL_LOCATIONS_FILTER_ID } from '#/utils/inventory/inventory-workbench-list';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

defineOptions({ name: 'InvAsideLocationStoreFilter' });

const props = withDefaults(
  defineProps<{
    /** 侧栏当前选中的父库房主键（含 number/string） */
    warehouseLocationId?: number | string | null;
    placeholder?: string;
  }>(),
  {
    placeholder: '全部货位',
  },
);

const emit = defineEmits<{
  change: [];
}>();

const locationStoreId = defineModel<number | string | undefined>('locationStoreId');

const storeOptions = ref<ApiOptionItem[]>([]);

const visible = computed(() => storeOptions.value.length > 0);

function resolveWarehouseId(): string | undefined {
  const raw = props.warehouseLocationId;
  if (raw === undefined || raw === null) {
    return undefined;
  }
  const s = String(raw).trim();
  if (s === '' || s === INV_ALL_LOCATIONS_FILTER_ID) {
    return undefined;
  }
  return s;
}

async function reloadStoreOptions() {
  const warehouseId = resolveWarehouseId();
  storeOptions.value = [];
  locationStoreId.value = undefined;
  if (!warehouseId) {
    return;
  }
  try {
    const rows = await listActiveWarehouseStoreOptionsApi({ id: warehouseId });
    storeOptions.value = (rows ?? []).map((r) => ({
      label: String(r.label ?? '').trim() || String(r.value ?? ''),
      value: preserveApiIdForRequest(r.value) ?? String(r.value ?? ''),
    }));
  } catch {
    storeOptions.value = [];
  }
}

function handleStoreChange() {
  emit('change');
}

watch(
  () => props.warehouseLocationId,
  () => {
    void reloadStoreOptions();
  },
  { immediate: true },
);
</script>

<template>
  <ElSelect
    v-if="visible"
    v-model="locationStoreId"
    class="min-w-0 w-full"
    :placeholder="placeholder"
    clearable
    filterable
    @change="handleStoreChange"
  >
    <ElOption
      v-for="item in storeOptions"
      :key="String(item.value)"
      :label="String(item.label ?? '')"
      :value="item.value as string | number"
    />
  </ElSelect>
</template>