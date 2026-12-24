<script setup lang="ts">
import type { MedicalTechEncounterScope, MedicalTechPatientQueueItemDto } from '#/api/medical-tech/medical-tech-execution.types';

defineOptions({ name: 'MobilePatientQueueCard' });

const props = defineProps<{
  encounterScope: MedicalTechEncounterScope;
  row: MedicalTechPatientQueueItemDto;
}>();

const emit = defineEmits<{
  select: [row: MedicalTechPatientQueueItemDto];
}>();

function demographicsText() {
  const parts = [
    String(props.row.genderEnumText ?? '').trim(),
    String(props.row.ageText ?? '').trim(),
  ].filter(Boolean);
  return parts.join(' / ');
}

function locationText() {
  if (props.encounterScope === 'INPATIENT') {
    const parts = [
      String(props.row.wardName ?? '').trim(),
      String(props.row.houseName ?? '').trim(),
      String(props.row.bedName ?? '').trim()
        ? `${String(props.row.bedName).trim()}床`
        : '',
    ].filter(Boolean);
    return parts.join(' · ') || '住院';
  }
  const slip = String(props.row.slipNo ?? '').trim();
  return slip ? `门诊号 ${slip}` : '门诊';
}
</script>

<template>
  <button class="m-mt-patient-card" type="button" @click="emit('select', row)">
    <div class="m-mt-patient-card__name-row">
      <span class="m-mt-patient-card__name">{{ row.patientName || '未命名' }}</span>
      <span v-if="demographicsText()" class="m-mt-patient-card__demographics">
        {{ demographicsText() }}
      </span>
    </div>
    <div class="m-mt-patient-card__line">{{ locationText() }}</div>
    <div v-if="row.encounterTime || row.statusEnumText" class="m-mt-patient-card__line">
      <template v-if="row.encounterTime">{{ row.encounterTime }}</template>
      <template v-if="row.encounterTime && row.statusEnumText"> · </template>
      <template v-if="row.statusEnumText">{{ row.statusEnumText }}</template>
    </div>
    <div class="m-mt-patient-card__tags">
      <span v-if="row.hasPendingDevice" class="m-mt-tag m-mt-tag--warn">待发耗材</span>
      <span v-if="row.nursingLevelName" class="m-mt-tag">{{ row.nursingLevelName }}</span>
      <span v-if="row.contractDisplay" class="m-mt-tag">{{ row.contractDisplay }}</span>
    </div>
  </button>
</template>
