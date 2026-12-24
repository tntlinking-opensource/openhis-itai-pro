import type { EChartsOption } from 'echarts';

import type { Ref } from 'vue';

import type { Nullable } from '@zxplat/types';

import type EchartsUI from './echarts-ui.vue';

import { computed, nextTick, watch } from 'vue';

import { usePreferences } from '@zxplat/preferences';

import {
  tryOnUnmounted,
  useDebounceFn,
  useResizeObserver,
  useTimeoutFn,
  useWindowSize,
} from '@vueuse/core';

import echarts from './echarts';

type EchartsUIType = typeof EchartsUI | undefined;

type EchartsThemeType = 'dark' | 'light' | null;

function useEcharts(chartRef: Ref<EchartsUIType>) {
  let chartInstance: echarts.ECharts | null = null;
  let cacheOptions: EChartsOption = {};

  const { isDark } = usePreferences();
  const { height, width } = useWindowSize();
  const resizeHandler: () => void = useDebounceFn(resize, 200);

  const getChartEl = (): HTMLElement | null => {
    const refValue = chartRef?.value as unknown;
    if (!refValue) return null;
    if (refValue instanceof HTMLElement) {
      return refValue;
    }
    const maybeComponent = refValue as { $el?: HTMLElement };
    return maybeComponent.$el ?? null;
  };

  const isElHidden = (el: HTMLElement | null): boolean => {
    if (!el) return true;
    return el.offsetHeight === 0 || el.offsetWidth === 0;
  };

  const getOptions = computed((): EChartsOption => {
    if (!isDark.value) {
      return {};
    }

    return {
      backgroundColor: 'transparent',
    };
  });

  /** DOM 被 v-if 卸掉重建后，旧 instance 仍指向已销毁节点，须按当前 el 重建 */
  const ensureChartInstance = (t?: EchartsThemeType) => {
    const el = getChartEl();
    if (!el) {
      return null;
    }
    if (chartInstance) {
      const boundDom = chartInstance.getDom();
      if (boundDom !== el) {
        chartInstance.dispose();
        chartInstance = null;
      }
    }
    if (!chartInstance) {
      chartInstance = echarts.init(el, t || isDark.value ? 'dark' : null);
    }
    return chartInstance;
  };

  const initCharts = (t?: EchartsThemeType) => {
    return ensureChartInstance(t) ?? undefined;
  };

  const renderEcharts = (
    options: EChartsOption,
    clear = true,
  ): Promise<Nullable<echarts.ECharts>> => {
    cacheOptions = options;
    const currentOptions = {
      ...options,
      ...getOptions.value,
    };
    return new Promise((resolve) => {
      if (chartRef.value?.offsetHeight === 0) {
        useTimeoutFn(async () => {
          resolve(await renderEcharts(currentOptions));
        }, 30);
        return;
      }
      nextTick(() => {
        const el = getChartEl();
        // 容器尚未挂载时不要空转重试，避免 v-if 卸载后死循环污染后续渲染
        if (!el) {
          resolve(null);
          return;
        }
        if (isElHidden(el)) {
          useTimeoutFn(async () => {
            resolve(await renderEcharts(currentOptions));
          }, 30);
          return;
        }
        useTimeoutFn(() => {
          const instance = ensureChartInstance();
          if (!instance) {
            resolve(null);
            return;
          }
          clear && instance.clear();
          instance.setOption(currentOptions);
          resolve(instance);
        }, 30);
      });
    });
  };

  function resize() {
    const el = getChartEl();
    if (isElHidden(el)) {
      return;
    }
    // 尺寸变化时若 DOM 已换，先绑到新节点再 resize
    ensureChartInstance()?.resize({
      animation: {
        duration: 300,
        easing: 'quadraticIn',
      },
    });
  }

  watch([width, height], () => {
    resizeHandler?.();
  });

  useResizeObserver(chartRef as never, resizeHandler);

  watch(isDark, () => {
    if (chartInstance) {
      chartInstance.dispose();
      chartInstance = null;
      initCharts();
      renderEcharts(cacheOptions);
      resize();
    }
  });

  tryOnUnmounted(() => {
    // 销毁实例，释放资源
    chartInstance?.dispose();
    chartInstance = null;
  });
  return {
    renderEcharts,
    resize,
    getChartInstance: () => chartInstance,
  };
}

export { useEcharts };

export type { EchartsUIType };
