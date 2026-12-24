<script setup lang="ts">
import type {
  MedicalTechEncounterScope,
  MedicalTechExecutionLineDto,
  MedicalTechExecutionQueueFilter,
  MedicalTechPatientQueueItemDto,
} from '#/api/medical-tech/medical-tech-execution.types';

import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { useUserStore } from '@zxplat/stores';

import { ElMessage, ElMessageBox } from 'element-plus';

import { MOBILE_MEDICAL_TECH_HOME } from '#/constants/app';
import { useAuthStore } from '#/store';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  collectDefaultSelectedServiceLines,
  isMedicalTechServiceRowSelectable,
} from '#/views/medical-tech/workstation/medical-tech-execution-selection';
import { buildMedicalTechDeviceLineKey } from '#/views/medical-tech/workstation/medical-tech-patient-map';
import { useMedicalTechExecutionSheet } from '#/views/medical-tech/workstation/use-medical-tech-execution-sheet';
import { useMedicalTechProcedureRecords } from '#/views/medical-tech/workstation/use-medical-tech-procedure-records';

import BottomActionBar from './components/bottom-action-bar.vue';
import ExecutionLineCard from './components/execution-line-card.vue';
import MobileShellHeader from './components/mobile-shell-header.vue';
import ProcedureRecordSheet from './components/procedure-record-sheet.vue';
import { readMobileMedicalTechPatient } from './mobile-patient-session';

import './mobile-medical-tech.css';

defineOptions({ name: 'MobileMedicalTechExecution' });

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const userStore = useUserStore();

function parseScope(raw: unknown): MedicalTechEncounterScope {
  return String(raw ?? '').toUpperCase() === 'INPATIENT' ? 'INPATIENT' : 'OUTPATIENT';
}

function parseQueueFilter(raw: unknown): MedicalTechExecutionQueueFilter {
  return String(raw ?? '').toUpperCase() === 'EXECUTED' ? 'EXECUTED' : 'PENDING';
}

const encounterScope = ref<MedicalTechEncounterScope>(parseScope(route.query.scope));
const executionQueueFilter = ref<MedicalTechExecutionQueueFilter>(
  parseQueueFilter(route.query.queueFilter),
);
const initialEncounterId = preserveApiIdForRequest(String(route.query.encounterId ?? '')) ?? '';
const selectedEncounterId = ref(initialEncounterId);
const selectedPatientSummary = ref<MedicalTechPatientQueueItemDto | null>(
  initialEncounterId
    ? readMobileMedicalTechPatient(initialEncounterId) ?? {
        encounterId: initialEncounterId,
        patientName: '',
      }
    : null,
);
const contentReloadToken = ref(0);

async function reloadPatientQueue() {
  // 移动执行页无左侧队列；占位满足 sheet 刷新契约
}

const {
  drawerOpen,
  drawerPage,
  drawerRows,
  drawerTotal,
  recordsLoading,
  openRecordsDrawer,
  handleDrawerPageChange,
  reloadProcedureRecords,
} = useMedicalTechProcedureRecords({
  encounterScope,
  selectedEncounterId,
});

const {
  serviceLines,
  deviceLines,
  selectedDeviceKeys,
  sheetLoading,
  totalSelectedCount,
  hasEncounterClinicalOrderBlocked,
  clinicalOrderBlockedMessage,
  canExecuteSelected,
  canCancelSelected,
  performLoading,
  cancelLoading,
  handleServiceSelectionChange,
  handleSupplyChange,
  handlePerform,
  handleCancel,
} = useMedicalTechExecutionSheet({
  encounterScope,
  executionQueueFilter,
  selectedEncounterId,
  selectedPatientSummary,
  reloadPatientQueue,
  reloadProcedureRecords,
  contentReloadToken,
});

const userText = computed(() => {
  const info = userStore.userInfo as { realName?: string; userName?: string; username?: string } | null;
  return (
    String(info?.realName ?? '').trim() ||
    String(info?.userName ?? info?.username ?? '').trim() ||
    ''
  );
});

const patientTitle = computed(() => {
  const name = String(selectedPatientSummary.value?.patientName ?? '').trim();
  return name || '执行单';
});

const patientMeta = computed(() => {
  const row = selectedPatientSummary.value;
  if (!row) {
    return encounterScope.value === 'INPATIENT' ? '住院' : '门诊';
  }
  const parts = [
    String(row.genderEnumText ?? '').trim(),
    String(row.ageText ?? '').trim(),
    encounterScope.value === 'INPATIENT'
      ? [row.wardName, row.bedName ? `${row.bedName}床` : ''].filter(Boolean).join(' ')
      : String(row.slipNo ?? '').trim(),
  ].filter(Boolean);
  return parts.join(' · ');
});

/** 当前已勾选诊疗行主键（requestId+table） */
const selectedServiceKeySet = ref(new Set<string>());

function serviceRowKey(row: MedicalTechExecutionLineDto): string {
  return `${preserveApiIdForRequest(row.requestId) ?? ''}|${row.requestTable}`;
}

function isServiceChecked(row: MedicalTechExecutionLineDto): boolean {
  return selectedServiceKeySet.value.has(serviceRowKey(row));
}

function isDeviceChecked(row: MedicalTechExecutionLineDto): boolean {
  return selectedDeviceKeys.value.includes(buildMedicalTechDeviceLineKey(row));
}

function syncServiceSelectionFromKeys() {
  const rows = serviceLines.value.filter((row) => selectedServiceKeySet.value.has(serviceRowKey(row)));
  handleServiceSelectionChange(rows);
}

function toggleService(row: MedicalTechExecutionLineDto) {
  if (!isMedicalTechServiceRowSelectable(row) || hasEncounterClinicalOrderBlocked.value) {
    return;
  }
  const key = serviceRowKey(row);
  const next = new Set(selectedServiceKeySet.value);
  if (next.has(key)) {
    next.delete(key);
  } else {
    next.add(key);
  }
  selectedServiceKeySet.value = next;
  syncServiceSelectionFromKeys();
}

function toggleDevice(row: MedicalTechExecutionLineDto) {
  if (encounterScope.value === 'INPATIENT') {
    return;
  }
  const key = buildMedicalTechDeviceLineKey(row);
  const checked = !selectedDeviceKeys.value.includes(key);
  handleSupplyChange(key, checked);
}

function applyDefaultServiceSelection() {
  const defaults = collectDefaultSelectedServiceLines(serviceLines.value);
  selectedServiceKeySet.value = new Set(defaults.map((row) => serviceRowKey(row)));
  syncServiceSelectionFromKeys();
}

watch(
  serviceLines,
  async () => {
    await nextTick();
    applyDefaultServiceSelection();
  },
  { deep: false },
);

function goBack() {
  void router.push(MOBILE_MEDICAL_TECH_HOME);
}

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确认退出登录？', '退出', { type: 'warning' });
  } catch {
    return;
  }
  void authStore.logout(true);
}

function handleRefresh() {
  contentReloadToken.value += 1;
}

onMounted(() => {
  if (!initialEncounterId) {
    ElMessage.warning('缺少就诊信息');
    void router.replace(MOBILE_MEDICAL_TECH_HOME);
  }
});
</script>

<template>
  <div class="m-mt-page" v-loading="sheetLoading">
    <MobileShellHeader
      :meta="patientMeta"
      show-back
      :title="patientTitle"
      :user-text="userText"
      @back="goBack"
      @logout="handleLogout"
      @refresh="handleRefresh"
    />

    <div class="m-mt-exec-body">
      <div v-if="hasEncounterClinicalOrderBlocked" class="m-mt-alert">
        {{ clinicalOrderBlockedMessage }}（不可执行或取消执行）
      </div>

      <h2 class="m-mt-section-title">诊疗项目</h2>
      <div v-if="serviceLines.length === 0 && !sheetLoading" class="m-mt-empty">暂无诊疗项目</div>
      <ExecutionLineCard
        v-for="row in serviceLines"
        :key="serviceRowKey(row)"
        :checked="isServiceChecked(row)"
        :disabled="hasEncounterClinicalOrderBlocked"
        kind="service"
        :row="row"
        @toggle="toggleService(row)"
      />

      <h2 class="m-mt-section-title">耗材</h2>
      <div v-if="deviceLines.length === 0 && !sheetLoading" class="m-mt-empty">暂无耗材</div>
      <ExecutionLineCard
        v-for="row in deviceLines"
        :key="buildMedicalTechDeviceLineKey(row)"
        :checked="isDeviceChecked(row)"
        :disabled="encounterScope === 'INPATIENT' || hasEncounterClinicalOrderBlocked"
        kind="device"
        :row="row"
        @toggle="toggleDevice(row)"
      />
    </div>

    <BottomActionBar
      :can-cancel="canCancelSelected"
      :can-execute="canExecuteSelected"
      :cancel-loading="cancelLoading"
      :execute-count="totalSelectedCount"
      :perform-loading="performLoading"
      @cancel="handleCancel"
      @perform="handlePerform"
      @records="openRecordsDrawer"
    />

    <ProcedureRecordSheet
      v-model="drawerOpen"
      :loading="recordsLoading"
      :page-no="drawerPage.pageNo"
      :page-size="drawerPage.pageSize"
      :rows="drawerRows"
      :total="drawerTotal"
      @page-change="handleDrawerPageChange"
    />
  </div>
</template>
