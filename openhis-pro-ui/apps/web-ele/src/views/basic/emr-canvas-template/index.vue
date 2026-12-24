<script setup lang="ts">
/**
 * 入口必须走 `#/`，院点 override 才能稳定命中（glob 相对路径不一定改道）。
 * Canvas 病历模板管理已升主线；院点仅保留差异覆盖。
 */
import EmrCanvasTemplatePage from '#/views/basic/emr-canvas-template/EmrCanvasTemplatePage.vue';

defineOptions({
  name: 'EmrCanvasTemplate',
});
</script>

<template>
  <EmrCanvasTemplatePage />
</template>
