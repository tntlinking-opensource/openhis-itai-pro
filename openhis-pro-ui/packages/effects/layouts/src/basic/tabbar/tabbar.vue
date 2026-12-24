<script lang="ts" setup>
import { computed } from 'vue';
import { useRoute } from 'vue-router';

import { useContentMaximize, useTabs } from '@zxplat/hooks';
import { preferences } from '@zxplat/preferences';
import { useTabbarStore } from '@zxplat/stores';

import { TabsToolMore, TabsToolScreen, TabsView } from '@zxplat-core/tabs-ui';

import { useTabbar } from './use-tabbar';

defineOptions({
  name: 'LayoutTabbar',
});

defineProps<{ showIcon?: boolean; theme?: string }>();

const route = useRoute();
const tabbarStore = useTabbarStore();
const { contentIsMaximize, toggleMaximize } = useContentMaximize();
const { unpinTab } = useTabs();

const { createContextMenus, currentActive, currentTabs, handleClick, handleClose } = useTabbar();

const menus = computed(() => {
  const tab = tabbarStore.getTabByKey(currentActive.value);
  const menus = createContextMenus(tab);
  return menus.map((item) => {
    return {
      ...item,
      label: item.text,
      value: item.key,
    };
  });
});

// 刷新后如果不保持tab状态，关闭其他tab
if (!preferences.tabbar.persist) {
  tabbarStore.closeOtherTabs(route);
}
</script>

<template>
  <div class="flex w-full items-center" :style="{ height: 'var(--vben-tabbar-height, 38px)' }">
    <TabsView
      :active="currentActive"
      :class="theme"
      :context-menus="createContextMenus"
      :draggable="preferences.tabbar.draggable"
      :show-icon="showIcon"
      :style-type="preferences.tabbar.styleType"
      :tabs="currentTabs"
      :wheelable="preferences.tabbar.wheelable"
      :middle-click-to-close="preferences.tabbar.middleClickToClose"
      class="min-w-0 flex-1"
      @close="handleClose"
      @sort-tabs="tabbarStore.sortTabs"
      @unpin="unpinTab"
      @update:active="handleClick"
    />
    <div class="flex-center shrink-0 self-stretch">
      <slot name="tools-before"></slot>
      <TabsToolMore v-if="preferences.tabbar.showMore" :menus="menus" />
      <TabsToolScreen
        v-if="preferences.tabbar.showMaximize"
        :screen="contentIsMaximize"
        @change="toggleMaximize"
        @update:screen="toggleMaximize"
      />
    </div>
  </div>
</template>
