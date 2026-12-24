<script setup lang="ts">
import type { MedicalTechExecutionLineDto } from '#/api/medical-tech/medical-tech-execution.types';

import {
  canCancelMedicalTechDeviceLine,
  canCancelMedicalTechServiceLine,
  canExecuteMedicalTechDeviceLine,
  canExecuteMedicalTechServiceLine,
  isMedicalTechServiceRowSelectable,
  resolveMedicalTechNetExecutedCount,
} from '#/views/medical-tech/workstation/medical-tech-execution-selection';

defineOptions({ name: 'MobileExecutionLineCard' });

const props = withDefaults(
  defineProps<{
    checked?: boolean;
    disabled?: boolean;
    kind: 'device' | 'service';
    row: MedicalTechExecutionLineDto;
  }>(),
  {
    checked: false,
    disabled: false,
  },
);

const emit = defineEmits<{
  toggle: [];
}>();

function isSelectable(): boolean {
  if (props.disabled) return false;
  if (props.kind === 'service') {
    return isMedicalTechServiceRowSelectable(props.row);
  }
  if (props.row.selectable === false) return false;
  return (
    canExecuteMedicalTechDeviceLine(props.row) || canCancelMedicalTechDeviceLine(props.row)
  );
}

function statusText(): string {
  if (props.kind === 'service') {
    const net = resolveMedicalTechNetExecutedCount(props.row);
    const planned = props.row.plannedExecutionCount ?? 0;
    const parts = [`已执行 ${net}/${planned}`];
    if (canExecuteMedicalTechServiceLine(props.row)) parts.push('可执行');
    if (canCancelMedicalTechServiceLine(props.row)) parts.push('可取消');
    return parts.join(' · ');
  }
  const status =
    String(props.row.dispenseStatusEnumText ?? '').trim() ||
    String(props.row.dispenseStatusEnum ?? '').trim() ||
    '耗材';
  const parts = [status];
  if (canExecuteMedicalTechDeviceLine(props.row)) parts.push('可执行');
  if (canCancelMedicalTechDeviceLine(props.row)) parts.push('可取消');
  return parts.join(' · ');
}

function metaText(): string {
  if (props.kind === 'service') {
    return [
      String(props.row.requesterName ?? '').trim(),
      String(props.row.prescriptionNo ?? '').trim(),
      String(props.row.remark ?? '').trim(),
    ]
      .filter(Boolean)
      .join(' · ');
  }
  return [
    String(props.row.specification ?? '').trim(),
    String(props.row.lotNumber ?? '').trim()
      ? `批号 ${String(props.row.lotNumber).trim()}`
      : '',
    props.row.quantity != null ? `数量 ${props.row.quantity}` : '',
  ]
    .filter(Boolean)
    .join(' · ');
}

function onClick() {
  if (!isSelectable()) return;
  emit('toggle');
}
</script>

<template>
  <div
    class="m-mt-line-card"
    :class="{ 'is-checked': checked, 'is-disabled': !isSelectable() }"
    role="checkbox"
    :aria-checked="checked"
    :aria-disabled="!isSelectable()"
    tabindex="0"
    @click="onClick"
    @keydown.enter.prevent="onClick"
    @keydown.space.prevent="onClick"
  >
    <span class="m-mt-line-card__check" :data-checked="checked ? '1' : '0'" />
    <div class="m-mt-line-card__main">
      <div class="m-mt-line-card__title">{{ row.itemName || row.itemCode || '未命名项目' }}</div>
      <div class="m-mt-line-card__meta">{{ statusText() }}</div>
      <div v-if="metaText()" class="m-mt-line-card__meta">{{ metaText() }}</div>
    </div>
  </div>
</template>
