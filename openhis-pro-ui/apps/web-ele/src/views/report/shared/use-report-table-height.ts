import { nextTick, onActivated, onBeforeUnmount, onMounted, ref } from 'vue';

/** 报表列表表格可视高度：随容器 ResizeObserver 自适应。 */
export function useReportTableHeight(initialHeight = 420) {
  const tableWrapRef = ref<HTMLElement | null>(null);
  const tableHeight = ref(initialHeight);

  let tableResizeObserver: null | ResizeObserver = null;
  /** 取消过期的延迟量高（连续翻页 / 快速 Resize 时只保留最后一次）。 */
  let scheduleToken = 0;

  /** 根据容器当前 clientHeight 同步写入表格可视高度。 */
  function updateTableHeight() {
    const el = tableWrapRef.value;
    if (!el) {
      return;
    }
    const height = el.clientHeight;
    if (height > 0) {
      tableHeight.value = height;
    }
  }

  /**
   * 布局稳定后再量高。
   * 首屏 Page auto-content-height（约 30ms）与 KeepAlive 激活后，过早量高会偏大，
   * 表体盖住底部分页，表现为「第一页卡一半、翻页才好」。
   */
  function scheduleUpdateTableHeight() {
    const token = ++scheduleToken;
    void nextTick(async () => {
      if (token !== scheduleToken) {
        return;
      }
      updateTableHeight();
      await new Promise<void>((resolve) => {
        requestAnimationFrame(() => {
          requestAnimationFrame(() => resolve());
        });
      });
      if (token !== scheduleToken) {
        return;
      }
      updateTableHeight();
      window.setTimeout(() => {
        if (token !== scheduleToken) {
          return;
        }
        updateTableHeight();
      }, 50);
    });
  }

  /** 绑定表格容器尺寸监听。 */
  function bindTableResizeObserver() {
    tableResizeObserver?.disconnect();
    const el = tableWrapRef.value;
    if (!el || typeof ResizeObserver === 'undefined') {
      return;
    }
    tableResizeObserver = new ResizeObserver(() => {
      updateTableHeight();
    });
    tableResizeObserver.observe(el);
    scheduleUpdateTableHeight();
  }

  onMounted(async () => {
    await nextTick();
    bindTableResizeObserver();
  });

  // KeepAlive 切回标签时容器尺寸可能已变，须重新量高
  onActivated(() => {
    scheduleUpdateTableHeight();
  });

  onBeforeUnmount(() => {
    scheduleToken += 1;
    tableResizeObserver?.disconnect();
    tableResizeObserver = null;
  });

  return {
    tableWrapRef,
    tableHeight,
    updateTableHeight,
    scheduleUpdateTableHeight,
    bindTableResizeObserver,
  };
}
