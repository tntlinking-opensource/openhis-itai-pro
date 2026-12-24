<script setup lang="ts">
import type { ServiceApplyKind } from '../service-apply/service-apply.types';
import type { ServiceApplyDocumentGroup } from '../service-apply/service-apply-doc-groups';

import { ref } from 'vue';

import AdviceWorkspace from './components/advice-workspace.vue';

defineOptions({ name: 'Advice' });

const props = withDefaults(
  defineProps<{
    encounterId?: string;
    patientId?: string;
  }>(),
  { encounterId: '', patientId: '' },
);

const emit = defineEmits<{
  'open-apply': [kind: ServiceApplyKind];
  'edit-apply': [group: ServiceApplyDocumentGroup];
}>();

const workspaceRef = ref<InstanceType<typeof AdviceWorkspace> | null>(null);

defineExpose({
  loadAdviceInit: () => workspaceRef.value?.loadAdviceInit(),
  reload: () => workspaceRef.value?.reload(),
  /** 总览快捷开立：打开西药/输液编辑卡 */
  openAdviceEditor: (kind?: 'DEVICE' | 'INFUSION' | 'MEDICATION') =>
    workspaceRef.value?.openAdviceEditor(kind ?? 'MEDICATION'),
});
</script>

<template>
  <AdviceWorkspace
    ref="workspaceRef"
    v-bind="props"
    @open-apply="emit('open-apply', $event)"
    @edit-apply="emit('edit-apply', $event)"
  />
</template>
