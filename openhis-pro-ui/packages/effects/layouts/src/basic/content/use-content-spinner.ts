import type { RouteLocationNormalized } from 'vue-router';

import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';

import { $t } from '@zxplat/locales';
import { preferences } from '@zxplat/preferences';

function resolveRouteLabel(to: RouteLocationNormalized): string {
  const candidates: unknown[] = [to.meta?.title];
  for (let i = to.matched.length - 1; i >= 0; i -= 1) {
    candidates.push(to.matched[i]?.meta?.title);
  }
  for (const raw of candidates) {
    if (typeof raw !== 'string') {
      continue;
    }
    const text = raw.trim();
    if (!text) {
      continue;
    }
    // 国际化 key（如 page.xxx）走 $t；中文标题直接用
    if (text.includes('.')) {
      try {
        const translated = $t(text);
        if (translated && translated !== text) {
          return translated;
        }
      } catch {
        // ignore
      }
      continue;
    }
    return text;
  }
  if (typeof to.name === 'string' && to.name.trim()) {
    return to.name.trim();
  }
  return '';
}

function buildLoadingMessage(to: RouteLocationNormalized): string {
  const label = resolveRouteLabel(to);
  if (label) {
    return `正在打开「${label}」…`;
  }
  return '正在加载页面…';
}

function useContentSpinner() {
  const spinning = ref(false);
  const loadingMessage = ref('正在加载页面…');
  const startTime = ref(0);
  const router = useRouter();
  const minShowTime = 500; // 最小显示时间
  const enableLoading = computed(() => preferences.transition.loading);

  // 结束加载动画（立即停：导航失败场景不能再等最小展示时间）
  const stopSpinningNow = () => {
    spinning.value = false;
  };

  // 结束加载动画
  const onEnd = () => {
    if (!enableLoading.value) {
      return;
    }
    const processTime = performance.now() - startTime.value;
    if (processTime < minShowTime) {
      setTimeout(() => {
        spinning.value = false;
      }, minShowTime - processTime);
    } else {
      spinning.value = false;
    }
  };

  // 路由前置守卫
  router.beforeEach((to) => {
    if (!enableLoading.value || to.meta.iframeSrc) {
      return true;
    }
    // 已打开页：清掉可能残留的遮罩（从空白/失败页切回时否则会一直挡住内容）
    if (to.meta.loaded) {
      stopSpinningNow();
      return true;
    }
    startTime.value = performance.now();
    loadingMessage.value = buildLoadingMessage(to);
    spinning.value = true;
    return true;
  });

  // 路由后置守卫：无论是否已 loaded，导航结束后都须收口遮罩
  router.afterEach((to) => {
    if (!enableLoading.value || to.meta.iframeSrc) {
      return true;
    }
    if (to.meta.loaded) {
      stopSpinningNow();
      return true;
    }
    onEnd();
    return true;
  });

  // 动态 import / 守卫异常时 afterEach 不触发，必须在此关掉转圈，否则会一直卡着
  router.onError(() => {
    stopSpinningNow();
  });

  return { loadingMessage, spinning };
}

export { useContentSpinner };
