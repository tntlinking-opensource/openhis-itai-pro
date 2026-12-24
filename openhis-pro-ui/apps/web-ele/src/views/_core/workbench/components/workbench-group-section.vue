<script setup lang="ts">
import type { WorkbenchGroupView } from '../workbench-types';

import { computed } from 'vue';

import WorkbenchShortcutCard from './workbench-shortcut-card.vue';

interface Props {
  group: WorkbenchGroupView;
}

defineOptions({
  name: 'WorkbenchGroupSection',
});

const props = defineProps<Props>();

const emit = defineEmits<{
  navigate: [path: string];
}>();

/** 每组固定 6 格一行；菜单占前几格，其余用浅槽补齐 */
const ROW_SIZE = 6;

const visibleItems = computed(() => (props.group.items ?? []).slice(0, ROW_SIZE));

const placeholderCount = computed(() =>
  Math.max(0, ROW_SIZE - visibleItems.value.length),
);

/** 左侧分组名只展示两字，避免长标题撑宽与省略号 */
const shortTitle = computed(() => {
  const title = props.group.config.title ?? '';
  return title.slice(0, 2);
});
</script>

<template>
  <section class="workbench-group">
    <div class="workbench-group__side">
      <span class="workbench-group__mark" aria-hidden="true" />
      <h3 class="workbench-group__title" :title="group.config.title">{{ shortTitle }}</h3>
    </div>

    <div class="workbench-group__grid">
      <WorkbenchShortcutCard
        v-for="item in visibleItems"
        :key="item.routeName"
        :item="item"
        @click="emit('navigate', item.path)"
      />
      <div
        v-for="index in placeholderCount"
        :key="`slot-${index}`"
        class="workbench-group__slot"
        aria-hidden="true"
      />
    </div>
  </section>
</template>

<style scoped>
.workbench-group {
  display: grid;
  grid-template-columns: 40px minmax(0, 1fr);
  gap: 6px;
  align-items: center;
  padding: 8px 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: color-mix(in srgb, var(--el-color-primary) 4%, #fff);
}

.workbench-group__side {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 5px;
  min-width: 0;
}

.workbench-group__mark {
  flex-shrink: 0;
  width: 3px;
  height: 14px;
  border-radius: 1px;
  background: var(--el-color-primary);
}

.workbench-group__title {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
  line-height: 20px;
  color: var(--el-color-primary);
  white-space: nowrap;
}

.workbench-group__grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 8px;
  height: 56px;
  overflow: hidden;
}

.workbench-group__slot {
  height: 56px;
  border: 1px dashed var(--el-border-color-lighter);
  border-radius: 6px;
  background: color-mix(in srgb, var(--el-color-primary) 3%, #fff);
}
</style>
