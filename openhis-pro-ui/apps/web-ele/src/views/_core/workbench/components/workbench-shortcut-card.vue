<script setup lang="ts">
import type { WorkbenchShortcutItem } from '../workbench-types';

import { IconifyIcon } from '@zxplat/icons';

interface Props {
  item: WorkbenchShortcutItem;
  removable?: boolean;
}

defineOptions({
  name: 'WorkbenchShortcutCard',
});

withDefaults(defineProps<Props>(), {
  removable: false,
});

const emit = defineEmits<{
  click: [item: WorkbenchShortcutItem];
  remove: [item: WorkbenchShortcutItem];
}>();
</script>

<template>
  <div
    role="button"
    tabindex="0"
    class="workbench-shortcut-card"
    :class="{ 'workbench-shortcut-card--removable': removable }"
    @click="emit('click', item)"
    @keydown.enter="emit('click', item)"
  >
    <button
      v-if="removable"
      type="button"
      class="workbench-shortcut-card__remove"
      aria-label="移除快捷入口"
      @click.stop="emit('remove', item)"
    >
      ×
    </button>
    <span class="workbench-shortcut-card__icon">
      <IconifyIcon
        :icon="item.icon || 'lucide:layout-grid'"
        class="workbench-shortcut-card__icon-svg"
      />
    </span>
    <span class="workbench-shortcut-card__title">{{ item.title }}</span>
  </div>
</template>

<style scoped>
.workbench-shortcut-card {
  position: relative;
  display: flex;
  width: 100%;
  height: 56px;
  min-width: 0;
  align-items: center;
  gap: 8px;
  padding: 0 12px;
  overflow: hidden;
  text-align: left;
  cursor: pointer;
  /* 全站统一同强度主题渐变，避免各按钮深浅不一抢视线 */
  background: linear-gradient(
    180deg,
    #fff 0%,
    color-mix(in srgb, var(--el-color-primary) 10%, #fff) 100%
  );
  border: 1px solid color-mix(in srgb, var(--el-color-primary) 16%, var(--el-border-color-lighter));
  border-radius: 6px;
  transition:
    border-color 0.15s ease,
    background 0.15s ease;
}

.workbench-shortcut-card:hover {
  background: linear-gradient(
    180deg,
    color-mix(in srgb, var(--el-color-primary) 4%, #fff) 0%,
    color-mix(in srgb, var(--el-color-primary) 14%, #fff) 100%
  );
  border-color: color-mix(in srgb, var(--el-color-primary) 32%, var(--el-border-color-lighter));
}

.workbench-shortcut-card--removable:hover .workbench-shortcut-card__remove {
  opacity: 1;
}

.workbench-shortcut-card__remove {
  position: absolute;
  top: 4px;
  right: 4px;
  z-index: 2;
  display: flex;
  width: 18px;
  height: 18px;
  align-items: center;
  justify-content: center;
  padding: 0;
  border: none;
  border-radius: 999px;
  background: rgb(15 23 42 / 8%);
  font-size: 13px;
  line-height: 1;
  color: var(--el-text-color-regular);
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.15s ease;
}

.workbench-shortcut-card__remove:hover {
  background: rgb(15 23 42 / 12%);
  color: var(--el-text-color-primary);
}

.workbench-shortcut-card__icon {
  position: relative;
  z-index: 1;
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 6px;
  /* 图标底/色跟当前主题 primary，避免写死明青/拂晓蓝 */
  background: color-mix(in srgb, var(--el-color-primary) 14%, #fff);
  color: var(--el-color-primary);
}

.workbench-shortcut-card__icon-svg {
  width: 16px;
  height: 16px;
  color: currentColor;
}

.workbench-shortcut-card__title {
  position: relative;
  z-index: 1;
  overflow: hidden;
  min-width: 0;
  flex: 1;
  font-size: 14px;
  font-weight: 600;
  line-height: 22px;
  color: var(--el-text-color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
