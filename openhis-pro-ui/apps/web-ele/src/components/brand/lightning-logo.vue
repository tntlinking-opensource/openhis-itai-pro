<script lang="ts" setup>
/**
 * 主线闪电标：内联 SVG + currentColor，颜色跟主题主色。
 */
defineOptions({ name: 'LightningLogo' });

withDefaults(
  defineProps<{
    width?: number | string;
    color?: string;
    title?: string;
  }>(),
  {
    width: 48,
    color: 'hsl(var(--primary))',
    title: 'Logo',
  },
);
</script>

<template>
  <svg
    class="lightning-logo"
    xmlns="http://www.w3.org/2000/svg"
    viewBox="0 0 48 48"
    fill="none"
    role="img"
    :aria-label="title"
    :width="width"
    :style="{ color }"
  >
    <title>{{ title }}</title>
    <path
      fill="currentColor"
      fill-rule="evenodd"
      d="M27.2 2.4 10.8 25.1c-.55.76-.01 1.84.94 1.84h8.12l-3.56 16.9c-.28 1.32 1.4 2.12 2.3 1.1L44.2 20.7c.7-.8.13-2.06-.92-2.06h-9.4l5.05-14.3c.4-1.14-.8-2.2-1.93-1.74L27.2 2.4Z"
    />
  </svg>
</template>

<style scoped>
.lightning-logo {
  display: block;
  height: auto;
  overflow: visible;
  flex-shrink: 0;
}
</style>
