<script setup lang="ts">
import { cn } from '@zxplat-core/shared/utils';

import { CircleHelp } from 'lucide-vue-next';

import Tooltip from './tooltip.vue';

defineOptions({
  inheritAttrs: false,
});

defineProps<{ triggerClass?: string }>();
</script>

<template>
  <!--
    表单帮助对齐 Element Plus 深色 Tooltip（placement=top）：
    - 上浮避免横插进右侧控件区；
    - 深底白字 + 限宽换行，避免浅色长条盖住勾选框；
    - !z-[5000] 盖过 ElDialog（其叠层常 ≥ --popup-z-index 2000）。
  -->
  <Tooltip
    :delay-duration="200"
    side="top"
    content-class="!z-[5000] !max-w-[280px] !border-0 !rounded-[4px] !bg-[var(--el-text-color-primary,#303133)] !px-3 !py-2 !text-[12px] !leading-5 !text-white !shadow-[0_2px_12px_rgba(0,0,0,0.12)] whitespace-normal break-words"
  >
    <template #trigger>
      <slot name="trigger">
        <CircleHelp
          :class="
            cn(
              'inline-flex size-5 cursor-pointer text-foreground/80 hover:text-foreground',
              triggerClass,
            )
          "
        />
      </slot>
    </template>
    <slot></slot>
  </Tooltip>
</template>
