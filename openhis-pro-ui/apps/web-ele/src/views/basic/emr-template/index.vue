<script setup lang="ts">
/**
 * 兼容旧菜单 path=/basic/emr-template：统一进 Canvas 病历模板管理页。
 * 正式入口为 /basic/emr-canvas-template；本文件不再保留旧列表 UI。
 */
import EmrCanvasTemplatePage from '#/views/basic/emr-canvas-template/EmrCanvasTemplatePage.vue';

defineOptions({
  name: 'EmrTemplate',
});
</script>

<template>
  <EmrCanvasTemplatePage />
</template>
