<script setup lang="ts">
import { ref } from 'vue';

import { ElButton, ElDialog, ElRadio, ElRadioGroup } from 'element-plus';

import type { MetaChoiceDisplay } from '#/emr-canvas/utils/prompt-meta-choice-display';

defineOptions({ name: 'MetaChoiceDisplayDialog' });

const visible = ref(false);
const fieldLabel = ref('');
const choice = ref<MetaChoiceDisplay>('select');

let resolvePick: ((value: MetaChoiceDisplay | null) => void) | null = null;
let settled = false;

/** 打开对话框并等待用户选择；取消返回 null */
function open(label: string): Promise<MetaChoiceDisplay | null> {
  fieldLabel.value = label;
  choice.value = 'select';
  settled = false;
  visible.value = true;
  return new Promise((resolve) => {
    resolvePick = resolve;
  });
}

/** 结束等待并关闭（只结算一次，避免确认后 @close 再取消） */
function finish(value: MetaChoiceDisplay | null) {
  if (settled) return;
  settled = true;
  const resolve = resolvePick;
  resolvePick = null;
  visible.value = false;
  resolve?.(value);
}

/** 确认插入所选展示方式 */
function handleConfirm() {
  finish(choice.value);
}

/** 取消插入（含点遮罩关闭 / 右上角关闭） */
function handleCancel() {
  finish(null);
}

defineExpose({ open });
</script>

<template>
  <ElDialog
    v-model="visible"
    title="选择展示方式"
    width="420px"
    append-to-body
    :close-on-click-modal="false"
    @close="handleCancel"
  >
    <p class="meta-choice-display-dialog__hint">
      「{{ fieldLabel }}」是选项类字段，请选择纸面上的展示与操作方式：
    </p>
    <ElRadioGroup v-model="choice" class="meta-choice-display-dialog__radios">
      <ElRadio value="select">下拉选择</ElRadio>
      <ElRadio value="checkbox">复选框（方块）</ElRadio>
    </ElRadioGroup>
    <template #footer>
      <ElButton @click="handleCancel">取消</ElButton>
      <ElButton type="primary" @click="handleConfirm">插入</ElButton>
    </template>
  </ElDialog>
</template>

<style scoped>
.meta-choice-display-dialog__hint {
  margin: 0 0 14px;
  color: var(--el-text-color-primary);
  line-height: 1.5;
}

.meta-choice-display-dialog__radios {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: flex-start;
}
</style>
