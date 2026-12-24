<script lang="ts" setup>
import { computed, useSlots } from 'vue';

import { useRefresh } from '@zxplat/hooks';
import { RotateCw } from '@zxplat/icons';
import { preferences, usePreferences } from '@zxplat/preferences';
import { useAccessStore } from '@zxplat/stores';

import { VbenFullScreen, VbenIconButton } from '@zxplat-core/shadcn-ui';

import {
  GlobalSearch,
  LanguageToggle,
  PreferencesButton,
  ThemeToggle,
  TimezoneButton,
} from '../../widgets';

import { useHeaderMenuScroll } from './use-header-menu-scroll';

interface Props {
  /**
   * Logo 主题
   */
  theme?: string;
}

defineOptions({
  name: 'LayoutHeader',
});

withDefaults(defineProps<Props>(), {
  theme: 'light',
});

const emit = defineEmits<{ clearPreferencesAndLogout: [] }>();

const REFERENCE_VALUE = 50;

const accessStore = useAccessStore();
const { globalSearchShortcutKey } = usePreferences();
const slots = useSlots();
const { refresh } = useRefresh();

const rightSlots = computed(() => {
  const list: Array<{ index: number; name: string }> = [];
  if (preferences.widget.globalSearch) {
    list.push({
      index: REFERENCE_VALUE,
      name: 'global-search',
    });
  }

  if (preferences.widget.themeToggle) {
    list.push({
      index: REFERENCE_VALUE + 20,
      name: 'theme-toggle',
    });
  }
  if (preferences.widget.languageToggle) {
    list.push({
      index: REFERENCE_VALUE + 30,
      name: 'language-toggle',
    });
  }
  if (preferences.widget.timezone) {
    list.push({
      index: REFERENCE_VALUE + 40,
      name: 'timezone',
    });
  }
  if (preferences.widget.fullscreen) {
    list.push({
      index: REFERENCE_VALUE + 50,
      name: 'fullscreen',
    });
  }
  if (preferences.widget.notification) {
    list.push({
      index: REFERENCE_VALUE + 60,
      name: 'notification',
    });
  }

  Object.keys(slots).forEach((key) => {
    const name = key.split('-');
    if (key.startsWith('header-right')) {
      list.push({ index: Number(name[2]), name: key });
    }
  });

  if (slots['department-selector']) {
    list.push({ index: REFERENCE_VALUE + 95, name: 'department-selector' });
  }

  list.push({ index: REFERENCE_VALUE + 100, name: 'user-dropdown' });

  return list.toSorted((a, b) => a.index - b.index);
});

const leftSlots = computed(() => {
  const list: Array<{ index: number; name: string }> = [];

  if (preferences.widget.refresh) {
    list.push({
      index: 0,
      name: 'refresh',
    });
  }

  Object.keys(slots).forEach((key) => {
    const name = key.split('-');
    if (key.startsWith('header-left')) {
      list.push({ index: Number(name[2]), name: key });
    }
  });
  return list.toSorted((a, b) => a.index - b.index);
});

function clearPreferencesAndLogout() {
  emit('clearPreferencesAndLogout');
}

const { handleMenuWheel, menuScrollRef } = useHeaderMenuScroll();
</script>

<template>
  <template
    v-for="slot in leftSlots.filter((item) => item.index < REFERENCE_VALUE)"
    :key="slot.name"
  >
    <slot :name="slot.name">
      <template v-if="slot.name === 'refresh'">
        <VbenIconButton class="my-0 mr-1 rounded-md" @click="refresh">
          <RotateCw class="size-4" />
        </VbenIconButton>
      </template>
    </slot>
  </template>
  <!-- 工作台：与刷新同级，固定在刷新右侧，不进横向滚动菜单 -->
  <div v-if="$slots.workbench" class="header-workbench shrink-0">
    <slot name="workbench"></slot>
  </div>
  <div class="flex-center hidden lg:block">
    <slot name="breadcrumb"></slot>
  </div>
  <template
    v-for="slot in leftSlots.filter((item) => item.index > REFERENCE_VALUE)"
    :key="slot.name"
  >
    <slot :name="slot.name"></slot>
  </template>
  <div
    class="header-menu-area flex h-full min-w-0 flex-1 items-center"
    :class="`menu-align-${preferences.header.menuAlign}`"
  >
    <div
      ref="menuScrollRef"
      class="header-menu-scroll flex h-full min-w-0 flex-1 items-center"
      @wheel="handleMenuWheel"
    >
      <slot name="menu"></slot>
    </div>
  </div>
  <div class="flex h-full min-w-0 flex-shrink-0 items-center">
    <template v-for="slot in rightSlots" :key="slot.name">
      <slot :name="slot.name">
        <template v-if="slot.name === 'global-search'">
          <GlobalSearch
            :enable-shortcut-key="globalSearchShortcutKey"
            :menus="accessStore.accessMenus"
            class="mr-1 sm:mr-4"
          />
        </template>
        <template v-else-if="slot.name === 'preferences'">
          <PreferencesButton
            class="mr-1"
            @clear-preferences-and-logout="clearPreferencesAndLogout"
          />
        </template>
        <template v-else-if="slot.name === 'theme-toggle'">
          <ThemeToggle class="mr-1 mt-[2px]" />
        </template>
        <template v-else-if="slot.name === 'language-toggle'">
          <LanguageToggle class="mr-1" />
        </template>
        <template v-else-if="slot.name === 'fullscreen'">
          <VbenFullScreen class="mr-1" />
        </template>
        <template v-else-if="slot.name === 'timezone'">
          <TimezoneButton class="mr-1 mt-[2px]" />
        </template>
        <template v-else-if="slot.name === 'department-selector'">
          <slot name="department-selector"></slot>
        </template>
        <template v-else-if="slot.name === 'user-dropdown'">
          <slot name="user-dropdown"></slot>
        </template>
      </slot>
    </template>
  </div>
</template>
<style lang="scss" scoped>
.menu-align-start {
  --menu-align: start;
}

.menu-align-center {
  --menu-align: center;
}

.menu-align-end {
  --menu-align: end;
}

.header-workbench {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  height: 100%;
  margin-right: 2px;

  /*
   * 与右侧滚动区菜单项同高、垂直居中。
   * 勿 height:100%——会把胶囊撑满顶栏，视觉上比「基础数据」又高又偏上。
   */
  :deep(.vben-menu.is-horizontal) {
    width: auto;
    max-width: none;
    height: auto;
    align-items: center;
  }

  :deep(.vben-menu.is-horizontal > .vben-menu-item),
  :deep(.vben-menu.is-horizontal > .vben-sub-menu) {
    height: var(--menu-item-height, 40px);
  }
}

.header-menu-area {
  min-width: 0;
}

.header-menu-scroll {
  overflow-x: auto;
  overflow-y: hidden;
  /* 滚动区首尾留白，避免菜单项边框/阴影被裁切 */
  padding-right: 8px;
  scrollbar-width: none;
  will-change: scroll-position;

  &::-webkit-scrollbar {
    display: none;
  }

  :deep(.vben-menu.is-horizontal) {
    flex-shrink: 0;
    width: max-content;
    max-width: none;
  }
}
</style>
