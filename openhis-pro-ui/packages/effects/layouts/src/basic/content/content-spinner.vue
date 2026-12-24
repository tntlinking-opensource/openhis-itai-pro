<script lang="ts" setup>
import { useContentSpinner } from './use-content-spinner';

defineOptions({ name: 'LayoutContentSpinner' });

const { loadingMessage, spinning } = useContentSpinner();
</script>

<template>
  <!-- 与登录同口径：顶部 NProgress + 中间文案；v-show 避免残留遮罩挡内容 -->
  <div
    v-show="spinning"
    class="layout-content-spinner flex-center absolute left-0 top-0 z-100 size-full flex-col gap-4 bg-overlay-content backdrop-blur-sm"
    aria-live="polite"
    :aria-busy="spinning"
  >
    <div class="layout-content-spinner__ring" aria-hidden="true" />
    <div class="layout-content-spinner__text text-sm">
      {{ loadingMessage }}
    </div>
  </div>
</template>

<style scoped>
.layout-content-spinner__ring {
  width: 28px;
  height: 28px;
  border: 2px solid color-mix(in srgb, hsl(var(--primary)) 25%, transparent);
  border-top-color: hsl(var(--primary));
  border-radius: 50%;
  animation: layout-content-spinner-rotate 0.7s linear infinite;
}

.layout-content-spinner__text {
  color: hsl(var(--foreground) / 80%);
}

@keyframes layout-content-spinner-rotate {
  to {
    transform: rotate(360deg);
  }
}
</style>
