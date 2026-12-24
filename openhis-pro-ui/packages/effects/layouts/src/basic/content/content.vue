<script lang="ts" setup>
import type { VNode } from 'vue';
import type {
  RouteLocationNormalizedLoaded,
  RouteLocationNormalizedLoadedGeneric,
} from 'vue-router';

import { computed } from 'vue';
import { RouterView, useRoute } from 'vue-router';

import { preferences, usePreferences } from '@zxplat/preferences';
import { getTabKey, storeToRefs, useTabbarStore } from '@zxplat/stores';

import { IFrameRouterView } from '../../iframe';
import { Breadcrumb } from '../../widgets';

defineOptions({ name: 'LayoutContent' });

const tabbarStore = useTabbarStore();
const { keepAlive } = usePreferences();
const currentRoute = useRoute();

const { getCachedTabs, getExcludeCachedTabs, renderRouteView } = storeToRefs(tabbarStore);

/** 当前路由必须在 include 中，否则切回时 KeepAlive 不复用、内容区空白 */
const keepAliveInclude = computed(() => {
  const cached = getCachedTabs.value;
  const currentName = currentRoute.name;
  if ((!cached || cached.length === 0) && (currentName === undefined || currentName === null)) {
    return undefined;
  }
  const names = new Set<string>(cached ?? []);
  if (typeof currentName === 'string' && currentName) {
    names.add(currentName);
  }
  return names.size > 0 ? [...names] : undefined;
});

/**
 * 是否使用动画
 */
const getEnabledTransition = computed(() => {
  const { transition } = preferences;
  const transitionName = transition.name;
  return transitionName && transition.enable;
});

// 页面切换动画
function getTransitionName(_route: RouteLocationNormalizedLoaded) {
  // 如果偏好设置未设置，则不使用动画
  const { tabbar, transition } = preferences;
  const transitionName = transition.name;
  if (!transitionName || !transition.enable) {
    return;
  }

  // 标签页未启用或者未开启缓存，则使用全局配置动画
  if (!tabbar.enable || !keepAlive) {
    return transitionName;
  }

  // 已经打开且已经加载过的页面不使用动画
  // if (route.meta.loaded) {
  //   return;
  // }
  // 已经打开且已经加载过的页面不使用动画
  // const inTabs = getCachedTabs.value.includes(route.name as string);

  // return inTabs && route.meta.loaded ? undefined : transitionName;
  return transitionName;
}

/**
 * 转换组件，自动添加 name
 * @param component
 */
function transformComponent(component: VNode, route: RouteLocationNormalizedLoadedGeneric) {
  // 组件视图未找到，如果有设置后备视图，则返回后备视图，如果没有，则抛出错误
  if (!component) {
    console.error('Component view not found，please check the route configuration');
    return undefined;
  }

  const routeName = route.name as string;
  // 如果组件没有 name，则直接返回
  if (!routeName) {
    return component;
  }

  // KeepAlive 的 include 使用 route.name；必须与组件 name 一致，否则切页后不缓存/切回空白
  const type = component.type as { name?: string } | undefined;
  if (type && typeof type === 'object') {
    type.name = routeName;
  }

  return component;
}
</script>

<template>
  <div class="relative size-full overflow-hidden">
    <div
      v-if="preferences.breadcrumb.enable"
      class="bg-background-page fixed left-0 right-0 z-[1000] border-b border-gray-200 px-4 pb-2 pt-2"
    >
      <Breadcrumb
        :hide-when-only-one="preferences.breadcrumb.hideOnlyOne"
        :show-home="preferences.breadcrumb.showHome"
        :show-icon="preferences.breadcrumb.showIcon"
        :type="preferences.breadcrumb.styleType"
      />
    </div>
    <!--
      内容区贴边：对齐 L2 药品目录金标，布局层不再套 p-2 灰边。
      需要内边距的页在自身 Page content-class 上控制。
    -->
    <div
      :class="{
        'pt-[35px]': preferences.breadcrumb.enable,
      }"
      class="bg-background-page h-full"
    >
      <IFrameRouterView />
      <RouterView v-slot="{ Component, route }">
        <!--
          KeepAlive 与 Transition 不可 mode=out-in 叠用：切页签时 leave 完成后偶发不 enter，内容区整页空白。
          开启页签缓存时只用 KeepAlive；未开缓存时再用 Transition。
        -->
        <KeepAlive
          v-if="keepAlive"
          :exclude="getExcludeCachedTabs"
          :include="keepAliveInclude"
        >
          <component
            :is="transformComponent(Component, route)"
            v-if="renderRouteView && Component"
            v-show="!route.meta.iframeSrc"
            :key="getTabKey(route)"
            class="h-full"
          />
        </KeepAlive>
        <template v-else>
          <Transition
            v-if="getEnabledTransition"
            :name="getTransitionName(route)"
            appear
            mode="out-in"
          >
            <component
              :is="Component"
              v-if="renderRouteView && Component"
              :key="getTabKey(route)"
              class="h-full"
            />
          </Transition>
          <component
            :is="Component"
            v-else-if="renderRouteView && Component"
            :key="getTabKey(route)"
            class="h-full"
          />
        </template>
      </RouterView>
    </div>
  </div>
</template>
