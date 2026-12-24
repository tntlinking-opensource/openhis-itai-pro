import { createRouter, createWebHashHistory, createWebHistory } from 'vue-router';

import { resetStaticRoutes, stopProgress } from '@zxplat/utils';

import { ElMessage } from 'element-plus';

import {
  isChunkLoadError,
  tryReloadForChunkLoadError,
} from '#/utils/chunk-load-error';

import { createRouterGuard } from './guard';
import { routes } from './routes';

/**
 *  @zh_CN 创建vue-router实例
 */
const router = createRouter({
  history:
    import.meta.env.VITE_ROUTER_HISTORY === 'hash'
      ? createWebHashHistory(import.meta.env.VITE_BASE)
      : createWebHistory(import.meta.env.VITE_BASE),
  // 应该添加到路由的初始路由列表。
  routes,
  scrollBehavior: (to, _from, savedPosition) => {
    if (savedPosition) {
      return savedPosition;
    }
    return to.hash ? { behavior: 'smooth', el: to.hash } : { left: 0, top: 0 };
  },
  // 是否应该禁止尾部斜杠。
  // strict: true,
});

const resetRoutes = () => resetStaticRoutes(router, routes);

// 创建路由守卫
createRouterGuard(router);

router.onError((error, to) => {
  console.error('[router] navigation error', to?.fullPath, error?.message);
  // 导航异常时 afterEach 不会触发，手动停掉进度条防止卡死
  stopProgress();

  // 发版后旧 chunk / SPA 回退 HTML：自动刷新一次；冷却期内提示手动刷新，避免一直转圈
  if (isChunkLoadError(error)) {
    const reloaded = tryReloadForChunkLoadError();
    if (!reloaded) {
      ElMessage({
        type: 'error',
        duration: 0,
        showClose: true,
        message: '页面资源已更新或加载失败，请按 Ctrl+F5 强制刷新后重试',
      });
    }
  }
});

export { resetRoutes, router };
