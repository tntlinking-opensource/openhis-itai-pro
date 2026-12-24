<script setup lang="ts">
/**
 * 轻量 HTML 编辑（textarea），用于小程序公告等非病历场景。
 * 保持 v-model 字符串接口。
 */
import { ElInput } from 'element-plus';

withDefaults(
  defineProps<{
    modelValue?: string;
    placeholder?: string;
  }>(),
  {
    modelValue: '',
    placeholder: '请输入公告内容…',
  },
);

const emit = defineEmits<{
  'update:modelValue': [value: string];
}>();

function onInput(value: string) {
  emit('update:modelValue', value ?? '');
}
</script>

<template>
  <div class="html-rich-editor">
    <ElInput
      class="html-rich-editor__body"
      type="textarea"
      :model-value="modelValue"
      :placeholder="placeholder"
      :autosize="{ minRows: 12, maxRows: 24 }"
      @update:model-value="onInput"
    />
  </div>
</template>

<style scoped>
.html-rich-editor {
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  overflow: hidden;
  background: #fff;
}
.html-rich-editor__body {
  width: 100%;
}
.html-rich-editor__body :deep(textarea) {
  min-height: 280px;
  padding: 12px 14px;
  line-height: 1.7;
  font-size: 14px;
  border: none;
  border-radius: 0;
  box-shadow: none;
  resize: vertical;
}
</style>
