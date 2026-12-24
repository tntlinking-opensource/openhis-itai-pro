<script setup lang="ts">
import type { Component } from 'vue';

import type { ChromeShellPreset, ChromeShellType, ProductThemePreset } from '@zxplat/preferences';
import type { AnyFunction, ThemeModeType } from '@zxplat/types';

import { computed, useTemplateRef, watch } from 'vue';

import { useHoverToggle } from '@zxplat/hooks';
import { LockKeyhole, LogOut, MoonStar, Sun, SunMoon } from '@zxplat/icons';
import { $t } from '@zxplat/locales';
import { preferences, updatePreferences, usePreferences } from '@zxplat/preferences';
import { useAccessStore } from '@zxplat/stores';
import { isWindowsOs } from '@zxplat/utils';

import { useVbenModal } from '@zxplat-core/popup-ui';
import {
  Badge,
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuShortcut,
  DropdownMenuTrigger,
  VbenAvatar,
  VbenIcon,
} from '@zxplat-core/shadcn-ui';

import { useMagicKeys, whenever } from '@vueuse/core';

import { LockScreenModal } from '../lock-screen';

interface Props {
  /**
   * 头像
   */
  avatar?: string;
  /**
   * @zh_CN 描述
   */
  description?: string;
  /**
   * 是否启用快捷键
   */
  enableShortcutKey?: boolean;
  /**
   * 菜单数组
   */
  menus?: Array<{
    handler: AnyFunction;
    icon?: Component | Function | string;
    text: string;
  }>;

  /**
   * 产品品牌主题色（头像菜单内切换）；不传则不展示
   */
  themePresets?: ProductThemePreset[];

  /**
   * 顶栏皮肤（头像菜单内切换）；不传则不展示
   */
  chromeShellPresets?: ChromeShellPreset[];

  /**
   * 是否在头像菜单展示浅色/夜间/跟随系统
   */
  enableThemeMode?: boolean;

  /**
   * 标签文本
   */
  tagText?: string;
  /**
   * 文本
   */
  text?: string;
  /** 触发方式 */
  trigger?: 'both' | 'click' | 'hover';
  /** hover触发时，延迟响应的时间 */
  hoverDelay?: number;
}

defineOptions({
  name: 'UserDropdown',
});

const props = withDefaults(defineProps<Props>(), {
  avatar: '',
  description: '',
  enableShortcutKey: true,
  chromeShellPresets: () => [],
  enableThemeMode: false,
  menus: () => [],
  showShortcutKey: true,
  tagText: '',
  text: '',
  themePresets: () => [],
  trigger: 'click',
  hoverDelay: 500,
});

const emit = defineEmits<{ logout: [] }>();

const { globalLockScreenShortcutKey, globalLogoutShortcutKey } = usePreferences();
const accessStore = useAccessStore();
const [LockModal, lockModalApi] = useVbenModal({
  connectedComponent: LockScreenModal,
});
const [LogoutModal, logoutModalApi] = useVbenModal({
  onConfirm() {
    handleSubmitLogout();
  },
});

const refTrigger = useTemplateRef('refTrigger');
const refContent = useTemplateRef('refContent');
const [openPopover, hoverWatcher] = useHoverToggle(
  [refTrigger, refContent],
  () => props.hoverDelay,
);

watch(
  () => props.trigger === 'hover' || props.trigger === 'both',
  (val) => {
    if (val) {
      hoverWatcher.enable();
    } else {
      hoverWatcher.disable();
    }
  },
  {
    immediate: true,
  },
);

const altView = computed(() => (isWindowsOs() ? 'Alt' : '⌥'));

const enableLogoutShortcutKey = computed(() => {
  return props.enableShortcutKey && globalLogoutShortcutKey.value;
});

const enableLockScreenShortcutKey = computed(() => {
  return props.enableShortcutKey && globalLockScreenShortcutKey.value;
});

const enableShortcutKey = computed(() => {
  return props.enableShortcutKey && preferences.shortcutKeys.enable;
});

function handleOpenLock() {
  lockModalApi.open();
}

function handleSubmitLock(lockScreenPassword: string) {
  lockModalApi.close();
  accessStore.lockScreen(lockScreenPassword);
}

function handleLogout() {
  // emit
  logoutModalApi.open();
  openPopover.value = false;
}

function handleSubmitLogout() {
  emit('logout');
  logoutModalApi.close();
}

const showThemePresets = computed(() => (props.themePresets?.length ?? 0) > 0);

const showChromeShellPresets = computed(() => (props.chromeShellPresets?.length ?? 0) > 0);

const showThemePanel = computed(
  () => props.enableThemeMode || showThemePresets.value || showChromeShellPresets.value,
);

const activeThemeType = computed(() => preferences.theme.builtinType);

const activeChromeShell = computed(() => preferences.theme.chromeShell || 'mist');

const activeThemeMode = computed(() => preferences.theme.mode);

const themeModePresets: Array<{
  icon: Component;
  label: string;
  value: ThemeModeType;
}> = [
  { icon: Sun, label: $t('preferences.theme.light'), value: 'light' },
  { icon: MoonStar, label: $t('preferences.theme.dark'), value: 'dark' },
  { icon: SunMoon, label: $t('preferences.followSystem'), value: 'auto' },
];

function isThemeActive(theme: ProductThemePreset) {
  return activeThemeType.value === theme.type;
}

function handleSelectTheme(theme: ProductThemePreset) {
  updatePreferences({
    theme: {
      builtinType: theme.type,
      colorPrimary: theme.primaryColor || theme.color,
    },
  });
}

function isChromeShellActive(shell: ChromeShellPreset) {
  return activeChromeShell.value === shell.type;
}

function handleSelectChromeShell(shell: ChromeShellPreset) {
  const type = shell.type as ChromeShellType;
  updatePreferences({
    theme: {
      chromeShell: type,
      /** 石墨顶栏走半深色 header，便于图标/菜单暗底适配 */
      semiDarkHeader: type === 'graphite',
    },
  });
}

function handleSelectThemeMode(mode: ThemeModeType) {
  updatePreferences({
    theme: { mode },
  });
}

if (enableShortcutKey.value) {
  const keys = useMagicKeys();
  whenever(keys['Alt+KeyQ']!, () => {
    if (enableLogoutShortcutKey.value) {
      handleLogout();
    }
  });

  whenever(keys['Alt+KeyL']!, () => {
    if (enableLockScreenShortcutKey.value) {
      handleOpenLock();
    }
  });
}
</script>

<template>
  <LockModal
    v-if="preferences.widget.lockScreen"
    :avatar="avatar"
    :text="text"
    @submit="handleSubmitLock"
  />

  <LogoutModal
    :cancel-text="$t('common.cancel')"
    :confirm-text="$t('common.confirm')"
    :fullscreen-button="false"
    :title="$t('common.prompt')"
    centered
    content-class="px-8 min-h-10"
    footer-class="border-none mb-3 mr-3"
    header-class="border-none"
  >
    {{ $t('ui.widgets.logoutTip') }}
  </LogoutModal>

  <DropdownMenu v-model:open="openPopover">
    <DropdownMenuTrigger ref="refTrigger" :disabled="props.trigger === 'hover'">
      <div class="hover:bg-accent ml-1 mr-2 cursor-pointer rounded-full p-1.5">
        <div class="hover:text-accent-foreground flex-center">
          <VbenAvatar :alt="text" :src="avatar" class="size-8" dot />
        </div>
      </div>
    </DropdownMenuTrigger>
    <DropdownMenuContent class="mr-2 min-w-[240px] p-0 pb-1">
      <div ref="refContent">
        <DropdownMenuLabel class="flex items-center p-3">
          <VbenAvatar
            :alt="text"
            :src="avatar"
            class="size-12"
            dot
            dot-class="bottom-0 right-1 border-2 size-4 bg-green-500"
          />
          <div class="ml-2 w-full">
            <div
              v-if="tagText || text || $slots.tagText"
              class="text-foreground mb-1 flex items-center text-sm font-medium"
            >
              {{ text }}
              <slot name="tagText">
                <Badge v-if="tagText" class="ml-2 text-green-400">
                  {{ tagText }}
                </Badge>
              </slot>
            </div>
            <div class="text-muted-foreground text-xs font-normal">
              {{ description }}
            </div>
          </div>
        </DropdownMenuLabel>
        <DropdownMenuSeparator v-if="menus?.length" />
        <DropdownMenuItem
          v-for="menu in menus"
          :key="menu.text"
          class="mx-1 flex cursor-pointer items-center rounded-sm py-1 leading-8"
          @click="menu.handler"
        >
          <VbenIcon :icon="menu.icon" class="mr-2 size-4" />
          {{ menu.text }}
        </DropdownMenuItem>
        <template v-if="showThemePanel">
          <DropdownMenuSeparator />
          <div class="px-3 py-2" @pointerdown.stop>
            <template v-if="enableThemeMode">
              <div class="text-muted-foreground mb-2 text-xs">外观</div>
              <div class="mb-3 grid grid-cols-3 gap-1.5">
                <button
                  v-for="item in themeModePresets"
                  :key="item.value"
                  type="button"
                  class="flex flex-col items-center gap-1 rounded-md border px-1 py-1.5 transition-colors"
                  :class="
                    activeThemeMode === item.value
                      ? 'border-primary bg-primary/10 text-foreground'
                      : 'border-border text-muted-foreground hover:bg-accent'
                  "
                  :title="item.label"
                  :aria-label="item.label"
                  :aria-pressed="activeThemeMode === item.value"
                  @click.stop="handleSelectThemeMode(item.value)"
                >
                  <component :is="item.icon" class="size-4" />
                  <span class="text-[11px] leading-none">{{ item.label }}</span>
                </button>
              </div>
            </template>
            <template v-if="showThemePresets">
              <div class="text-muted-foreground mb-2 text-xs">主题色</div>
              <div class="grid grid-cols-3 gap-x-2 gap-y-2.5">
                <button
                  v-for="theme in themePresets"
                  :key="theme.type"
                  type="button"
                  class="flex flex-col items-center gap-1"
                  :title="theme.label"
                  :aria-label="theme.label"
                  :aria-pressed="isThemeActive(theme)"
                  @click.stop="handleSelectTheme(theme)"
                >
                  <span
                    class="flex size-8 items-center justify-center rounded-full border-2 transition-transform hover:scale-105"
                    :class="
                      isThemeActive(theme)
                        ? 'border-foreground'
                        : 'border-transparent'
                    "
                  >
                    <span
                      class="size-6 rounded-full shadow-sm"
                      :style="{ backgroundColor: theme.color }"
                    />
                  </span>
                  <span
                    class="text-[11px] leading-none"
                    :class="
                      isThemeActive(theme)
                        ? 'text-foreground font-medium'
                        : 'text-muted-foreground'
                    "
                  >
                    {{ theme.label }}
                  </span>
                </button>
              </div>
            </template>
            <template v-if="showChromeShellPresets">
              <div class="text-muted-foreground mb-2 mt-3 text-xs">顶栏皮肤</div>
              <div class="flex items-center gap-3">
                <button
                  v-for="shell in chromeShellPresets"
                  :key="shell.type"
                  type="button"
                  class="flex flex-col items-center gap-1"
                  :title="shell.label"
                  :aria-label="shell.label"
                  :aria-pressed="isChromeShellActive(shell)"
                  @click.stop="handleSelectChromeShell(shell)"
                >
                  <span
                    class="flex size-8 items-center justify-center rounded-md border-2 transition-transform hover:scale-105"
                    :class="
                      isChromeShellActive(shell)
                        ? 'border-foreground'
                        : 'border-transparent'
                    "
                  >
                    <span
                      class="size-6 rounded-sm shadow-sm"
                      :style="{ backgroundColor: shell.color }"
                    />
                  </span>
                  <span
                    class="text-[11px] leading-none"
                    :class="
                      isChromeShellActive(shell)
                        ? 'text-foreground font-medium'
                        : 'text-muted-foreground'
                    "
                  >
                    {{ shell.label }}
                  </span>
                </button>
              </div>
            </template>
          </div>
        </template>
        <DropdownMenuSeparator />
        <DropdownMenuItem
          v-if="preferences.widget.lockScreen"
          class="mx-1 flex cursor-pointer items-center rounded-sm py-1 leading-8"
          @click="handleOpenLock"
        >
          <LockKeyhole class="mr-2 size-4" />
          {{ $t('ui.widgets.lockScreen.title') }}
          <DropdownMenuShortcut v-if="enableLockScreenShortcutKey">
            {{ altView }} L
          </DropdownMenuShortcut>
        </DropdownMenuItem>
        <DropdownMenuSeparator v-if="preferences.widget.lockScreen" />
        <DropdownMenuItem
          class="mx-1 flex cursor-pointer items-center rounded-sm py-1 leading-8"
          @click="handleLogout"
        >
          <LogOut class="mr-2 size-4" />
          {{ $t('common.logout') }}
          <DropdownMenuShortcut v-if="enableLogoutShortcutKey">
            {{ altView }} Q
          </DropdownMenuShortcut>
        </DropdownMenuItem>
      </div>
    </DropdownMenuContent>
  </DropdownMenu>
</template>
