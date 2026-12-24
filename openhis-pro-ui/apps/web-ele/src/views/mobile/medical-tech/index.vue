<script setup lang="ts">
import type {
  MedicalTechEncounterScope,
  MedicalTechExecutionQueueFilter,
  MedicalTechInpatientStayFilter,
  MedicalTechPatientQueueItemDto,
} from '#/api/medical-tech/medical-tech-execution.types';

import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useUserStore } from '@zxplat/stores';

import { ElDatePicker, ElInput, ElMessageBox } from 'element-plus';

import { useAuthStore } from '#/store';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { useMedicalTechQueue } from '#/views/medical-tech/workstation/use-medical-tech-queue';

import MobileShellHeader from './components/mobile-shell-header.vue';
import PatientQueueCard from './components/patient-queue-card.vue';
import { stashMobileMedicalTechPatient } from './mobile-patient-session';

import './mobile-medical-tech.css';

defineOptions({ name: 'MobileMedicalTechQueue' });

const router = useRouter();
const authStore = useAuthStore();
const userStore = useUserStore();

const encounterScope = ref<MedicalTechEncounterScope>('OUTPATIENT');
const selectedEncounterId = ref('');
const selectedPatientSummary = ref<MedicalTechPatientQueueItemDto | null>(null);
const contentReloadToken = ref(0);

function bumpContentReload() {
  contentReloadToken.value += 1;
}

const {
  queueKeyword,
  queueDateRange,
  pendingDeviceOnly,
  executionQueueFilter,
  inpatientStayFilter,
  queueRows,
  queueLoading,
  queueNotInHospitalCapped,
  loadPatientQueue,
  handleQueueKeywordSearch,
  handleQueueDateRangeChange,
  handlePendingDeviceOnlyChange,
  handleExecutionQueueFilterChange,
  handleInpatientStayFilterChange,
  handleQueueRefresh,
} = useMedicalTechQueue({
  encounterScope,
  selectedEncounterId,
  selectedPatientSummary,
  bumpContentReload,
});

const userText = computed(() => {
  const info = userStore.userInfo as { realName?: string; userName?: string; username?: string } | null;
  return (
    String(info?.realName ?? '').trim() ||
    String(info?.userName ?? info?.username ?? '').trim() ||
    '已登录'
  );
});

const deptMeta = computed(() => {
  const hospital = String(authStore.getSelectedHospitalName() ?? '').trim();
  return hospital || '医技科室';
});

function setEncounterScope(scope: MedicalTechEncounterScope) {
  if (encounterScope.value === scope) return;
  encounterScope.value = scope;
}

function onDateRangeUpdate(value: unknown) {
  handleQueueDateRangeChange(
    Array.isArray(value) && value.length === 2
      ? ([String(value[0]), String(value[1])] as [string, string])
      : null,
  );
}

function openExecution(row: MedicalTechPatientQueueItemDto) {
  const encounterId = preserveApiIdForRequest(row.encounterId);
  if (!encounterId) {
    return;
  }
  stashMobileMedicalTechPatient(row);
  void router.push({
    path: '/m/medical-tech/execution',
    query: {
      encounterId,
      scope: encounterScope.value,
      queueFilter: executionQueueFilter.value,
    },
  });
}

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确认退出登录？', '退出', { type: 'warning' });
  } catch {
    return;
  }
  // logout 会按当前 /m 路径硬跳 /m/login
  void authStore.logout(true);
}

onMounted(() => {
  void loadPatientQueue();
});
</script>

<template>
  <div class="m-mt-page" v-loading="queueLoading">
    <MobileShellHeader
      :meta="deptMeta"
      title="医技执行"
      :user-text="userText"
      @logout="handleLogout"
      @refresh="handleQueueRefresh"
    >
      <div class="m-mt-scope-switch">
        <button
          class="m-mt-scope-switch__btn"
          :class="{ 'is-active': encounterScope === 'OUTPATIENT' }"
          type="button"
          @click="setEncounterScope('OUTPATIENT')"
        >
          门诊
        </button>
        <button
          class="m-mt-scope-switch__btn"
          :class="{ 'is-active': encounterScope === 'INPATIENT' }"
          type="button"
          @click="setEncounterScope('INPATIENT')"
        >
          住院
        </button>
      </div>
    </MobileShellHeader>

    <div class="m-mt-filters">
      <ElInput
        v-model="queueKeyword"
        clearable
        placeholder="姓名 / 卡号 / 床号"
        size="large"
        @clear="handleQueueKeywordSearch"
        @keyup.enter="handleQueueKeywordSearch"
      />
      <ElDatePicker
        :model-value="queueDateRange"
        end-placeholder="结束"
        range-separator="至"
        size="large"
        start-placeholder="开始"
        style="width: 100%"
        type="daterange"
        value-format="YYYY-MM-DD"
        @update:model-value="onDateRangeUpdate"
      />
      <div class="m-mt-filters__row">
        <button
          class="m-mt-chip"
          :class="{ 'is-active': executionQueueFilter === 'PENDING' }"
          type="button"
          @click="handleExecutionQueueFilterChange('PENDING' as MedicalTechExecutionQueueFilter)"
        >
          待执行
        </button>
        <button
          class="m-mt-chip"
          :class="{ 'is-active': executionQueueFilter === 'EXECUTED' }"
          type="button"
          @click="handleExecutionQueueFilterChange('EXECUTED' as MedicalTechExecutionQueueFilter)"
        >
          已执行
        </button>
        <button
          class="m-mt-chip"
          :class="{ 'is-active': pendingDeviceOnly }"
          type="button"
          @click="
            pendingDeviceOnly = !pendingDeviceOnly;
            handlePendingDeviceOnlyChange(pendingDeviceOnly);
          "
        >
          仅待发耗材
        </button>
      </div>
      <div v-if="encounterScope === 'INPATIENT'" class="m-mt-filters__row">
        <button
          class="m-mt-chip"
          :class="{ 'is-active': inpatientStayFilter === 'IN_HOSPITAL' }"
          type="button"
          @click="handleInpatientStayFilterChange('IN_HOSPITAL' as MedicalTechInpatientStayFilter)"
        >
          在院
        </button>
        <button
          class="m-mt-chip"
          :class="{ 'is-active': inpatientStayFilter === 'NOT_IN_HOSPITAL' }"
          type="button"
          @click="
            handleInpatientStayFilterChange('NOT_IN_HOSPITAL' as MedicalTechInpatientStayFilter)
          "
        >
          不在院
        </button>
      </div>
      <p v-if="queueNotInHospitalCapped" class="m-mt-hint m-mt-hint--warn">
        不在院队列已截断，请缩小日期或加关键字
      </p>
    </div>

    <div class="m-mt-list">
      <div v-if="!queueLoading && queueRows.length === 0" class="m-mt-empty">暂无患者</div>
      <PatientQueueCard
        v-for="row in queueRows"
        :key="String(row.encounterId)"
        :encounter-scope="encounterScope"
        :row="row"
        @select="openExecution"
      />
    </div>
  </div>
</template>
