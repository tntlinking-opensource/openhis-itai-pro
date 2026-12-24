<!--
  本诊诊断编辑弹窗：内嵌 DiagnosisList（含慢病等能力，与「诊断录入」Tab 一致）。
-->
<script setup lang="ts">
import { nextTick, ref, watch } from 'vue';

import { ElDialog } from 'element-plus';

import { DiagnosisList } from '#/components/doctor-station';

defineOptions({ name: 'DiagnosisEditorDialog' });

const props = withDefaults(
  defineProps<{
    modelValue: boolean;
    encounterId?: string;
    patientId?: string;
  }>(),
  {
    encounterId: '',
    patientId: '',
  },
);

const emit = defineEmits<{
  'update:modelValue': [value: boolean];
  saved: [];
}>();

const listRef = ref<null | { reload?: () => Promise<void> }>(null);

watch(
  () => props.modelValue,
  async (open) => {
    if (!open) return;
    await nextTick();
    await listRef.value?.reload?.();
  },
);

/** 关闭后通知宿主刷新诊断摘要 / 插入候选项 */
function handleClosed() {
  emit('saved');
}
</script>

<template>
  <ElDialog
    :model-value="modelValue"
    title="本诊诊断"
    width="960px"
    top="4vh"
    append-to-body
    destroy-on-close
    class="diagnosis-editor-dialog"
    @update:model-value="emit('update:modelValue', $event)"
    @closed="handleClosed"
  >
    <div class="diagnosis-editor-dialog__body">
      <DiagnosisList
        v-if="modelValue"
        ref="listRef"
        class="h-full min-h-0"
        :encounter-id="encounterId"
        :patient-id="patientId"
        station-scope="outpatient"
      />
    </div>
  </ElDialog>
</template>

<style scoped>
.diagnosis-editor-dialog__body {
  height: min(72vh, 720px);
  min-height: 420px;
}
</style>

<style>
.diagnosis-editor-dialog .el-dialog__body {
  padding: 8px 12px 16px;
}
</style>
