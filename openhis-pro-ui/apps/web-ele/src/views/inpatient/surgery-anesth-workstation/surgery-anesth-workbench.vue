<script setup lang="ts">
/**
 * 手麻工作台：左队列 + 右业务。
 * 手术站右侧挂执行（校对随执行自动走，划价挂在医嘱行下）+ 费用清单；
 * 麻醉站：开立 + 直接划价（无父项，anesthesia-pricing）+ 发退药汇总 + 费用。
 */
import type {
  PageSurgeryAnesthWorkstationPatientQueueRequest,
  PageSurgeryAnesthWorkstationPatientQueueResponse,
  SurgeryAnesthOrganizationOption,
  SurgeryAnesthWorkstationPatientQueueItemDto,
} from '#/api/inpatient/surgery-anesth-workstation/surgery-anesth-workstation.types';
import type { PatientInfoBarPayload } from '#/components/outpatient/patient-card.types';
import type { NurseStationModulePatient } from '#/views/inpatient/nurse-station/components/nurse-station-module-patient.types';
import type { SurgeryAnesthLargeScreenShortcut } from './patient-large-screen.vue';

import { computed, defineAsyncComponent, onMounted, ref } from 'vue';

import PatientInfoBar from '#/components/outpatient/patient-info-bar.vue';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

import SurgeryAnesthPatientLargeScreen from './patient-large-screen.vue';
import SurgeryAnesthPatientListPanel from './surgery-anesth-patient-list-panel.vue';
import { mapQueueRowToModulePatient } from './map-queue-row-to-module-patient';
import { useSurgeryAnesthPatientQueue } from './use-surgery-anesth-patient-queue';

defineOptions({ name: 'SurgeryAnesthWorkbench' });

export interface SurgeryAnesthOperationTab {
  key: string;
  label: string;
}

const OrderExecuteModule = defineAsyncComponent(
  () => import('#/views/inpatient/nurse-station/order-execute/index.vue'),
);
const InpatientBillingModule = defineAsyncComponent(
  () => import('#/views/inpatient/nurse-station/inpatient-billing/index.vue'),
);
const CostDetailsModule = defineAsyncComponent(
  () => import('#/views/inpatient/nurse-station/cost-details/index.vue'),
);
const DispenseSummaryModule = defineAsyncComponent(
  () => import('#/views/inpatient/nurse-station/dispense-summary/index.vue'),
);
const AnesthesiaApplyTab = defineAsyncComponent(
  () => import('#/views/inpatient/doctor-station/surgery-anesth/surgery-anesth-apply-tab.vue'),
);

const props = defineProps<{
  /** 站别：决定右侧挂接模块。 */
  stationKind: 'anesthesia' | 'surgery';
  listOrganizations: () => Promise<SurgeryAnesthOrganizationOption[]>;
  pagePatientQueue: (
    body: PageSurgeryAnesthWorkstationPatientQueueRequest,
  ) => Promise<PageSurgeryAnesthWorkstationPatientQueueResponse>;
  scopedFilterLabel: string;
  emptyNoOrgDescription: string;
  emptyNoPatientDescription: string;
  operationTabs: SurgeryAnesthOperationTab[];
  mainEmptyDescription: string;
}>();

const {
  admissionFilter,
  bootstrap,
  changeAdmissionFilter,
  changeKeyword,
  changeOrganizationIds,
  changeScopeFilter,
  changeStayScope,
  displayedQueueRows,
  filterPanelExpanded,
  hasNoOrgConfigured,
  keyword,
  loadPatientQueue,
  orgOptions,
  queueLoading,
  queueRows,
  refreshFilters,
  scopeFilter,
  selectPatient,
  selectedEncounterId,
  selectedOrganizationIds,
  stayScope,
  surgeryAnesthOrgCount,
  toggleFilterPanel,
  totalPatientCount,
} = useSurgeryAnesthPatientQueue({
  listOrganizations: () => props.listOrganizations(),
  pagePatientQueue: (body) => props.pagePatientQueue(body),
});

const activeTabKey = ref('');
/** 患者大屏默认收起，由左侧「展开患者大屏」打开。 */
const largeScreenVisible = ref(false);

const resolvedTabs = computed(() => props.operationTabs ?? []);

/** 大屏副标题。 */
const largeScreenStationTitle = computed(() =>
  props.stationKind === 'anesthesia' ? '麻醉工作站 · 患者大屏' : '手术工作站 · 患者大屏',
);

/** 大屏无科室时回落名。 */
const largeScreenFallbackName = computed(() =>
  props.stationKind === 'anesthesia' ? '麻醉工作站' : '手术工作站',
);

/** 大屏品牌字。 */
const largeScreenBrandMark = computed(() => (props.stationKind === 'anesthesia' ? '麻' : '术'));

/** 大屏卡片快捷入口：与右侧业务页签一一对应。 */
const largeScreenShortcuts = computed((): SurgeryAnesthLargeScreenShortcut[] =>
  resolvedTabs.value.map((tab) => ({
    key: tab.key,
    label: tab.label,
    tab: tab.key,
  })),
);

/** 当前选中队列行 → 护士站模块患者（单选数组）。 */
const selectedModulePatients = computed((): NurseStationModulePatient[] => {
  const id = selectedEncounterId.value;
  if (!id) {
    return [];
  }
  const row = queueRows.value.find((item) => String(item.encounterId) === id);
  const mapped = mapQueueRowToModulePatient(row);
  return mapped ? [mapped] : [];
});

/** 麻醉开立用患者主键。 */
const selectedPatientId = computed(() => selectedModulePatients.value[0]?.patientId ?? '');

/** 麻醉开立入院时间。 */
const selectedAdmissionTime = computed(
  () => selectedModulePatients.value[0]?.admissionAt ?? '',
);

/** 与住院医生站同口径的患者信息条（队列字段映射）。 */
const selectedPatientInfo = computed<PatientInfoBarPayload>(() => {
  const id = selectedEncounterId.value;
  if (!id) {
    return {
      encounterId: '',
      patientName: '',
      genderEnumText: undefined,
      ageText: '',
      phone: '',
      medicalRecordNo: '',
      idCard: '',
      serviceTypeName: '',
      contractDisplay: '',
      insutype: '',
      startTime: '',
      statusEnum: undefined,
    };
  }
  const row = queueRows.value.find((item) => String(item.encounterId) === id);
  if (!row) {
    return {
      encounterId: id,
      patientName: '',
      genderEnumText: undefined,
      ageText: '',
      phone: '',
      medicalRecordNo: '',
      idCard: '',
      serviceTypeName: '',
      contractDisplay: '',
      insutype: '',
      startTime: '',
      statusEnum: undefined,
    };
  }
  const wardBed = [(row.wardName ?? '').trim(), (row.bedName ?? '').trim()]
    .filter(Boolean)
    .join(' ');
  return {
    encounterId: row.encounterId,
    patientName: row.patientName,
    genderEnumText: row.genderEnumText,
    ageText: row.ageText,
    phone: (row.phone ?? '').trim(),
    medicalRecordNo: (row.encounterBusNo ?? '').trim(),
    idCard: (row.idCard ?? '').trim(),
    serviceTypeName: wardBed || (row.organizationName ?? '').trim(),
    contractDisplay: (row.contractDisplay ?? '').trim(),
    insutype: (row.insutype ?? '').trim(),
    startTime: row.startTime,
    statusEnum: row.statusEnum,
  };
});

/** 信息条右侧「医生」：队列主治。 */
const selectedAttendingDoctorName = computed(
  () => selectedModulePatients.value[0]?.attendingDoctorName ?? '',
);

onMounted(async () => {
  if (resolvedTabs.value.length > 0) {
    activeTabKey.value = resolvedTabs.value[0]!.key;
  }
  await bootstrap();
});

/**
 * 切换右侧业务 Tab。
 *
 * @param key Tab key
 */
function handleTabClick(key: string) {
  activeTabKey.value = key;
}

/** 展开患者一览大屏。 */
function openPatientLargeScreen() {
  largeScreenVisible.value = true;
}

/**
 * 大屏选人后进入工作台（默认首个业务页签）。
 *
 * @param row 队列行
 */
function leaveLargeScreenToPatient(row: SurgeryAnesthWorkstationPatientQueueItemDto, tabKey?: string) {
  const encounterId = preserveApiIdForRequest(row.encounterId);
  if (!encounterId) {
    return;
  }
  selectPatient(encounterId);
  const nextTab = (tabKey ?? '').trim() || resolvedTabs.value[0]?.key || '';
  if (nextTab) {
    activeTabKey.value = nextTab;
  }
  largeScreenVisible.value = false;
}

/** 大屏点卡：选中并进入首个页签。 */
function handleLargeScreenSelect(row: SurgeryAnesthWorkstationPatientQueueItemDto) {
  leaveLargeScreenToPatient(row);
}

/** 大屏快捷入口：选中并切到对应页签。 */
function handleLargeScreenShortcut(payload: {
  patient: SurgeryAnesthWorkstationPatientQueueItemDto;
  tab: string;
}) {
  leaveLargeScreenToPatient(payload.patient, payload.tab);
}

/** 大屏关键字回车：同步左侧检索并重拉队列。 */
function handleLargeScreenSearch(value: string) {
  changeKeyword(value);
}

/** 大屏刷新：保持筛选条件，仅重拉队列。 */
function handleLargeScreenRefresh() {
  void loadPatientQueue();
}
</script>

<template>
  <div class="sa-workbench">
    <SurgeryAnesthPatientListPanel
      org-stat-label="手麻科室"
      :scoped-filter-label="scopedFilterLabel"
      :keyword="keyword"
      :scope-filter="scopeFilter"
      :stay-scope="stayScope"
      :admission-filter="admissionFilter"
      :org-options="orgOptions"
      :selected-organization-ids="selectedOrganizationIds"
      :filter-panel-expanded="filterPanelExpanded"
      :queue-rows="displayedQueueRows"
      :queue-loading="queueLoading"
      :selected-encounter-id="selectedEncounterId"
      :total-patient-count="totalPatientCount"
      :surgery-anesth-org-count="surgeryAnesthOrgCount"
      :has-no-org-configured="hasNoOrgConfigured"
      :empty-no-org-description="emptyNoOrgDescription"
      :empty-no-patient-description="emptyNoPatientDescription"
      @change-keyword="changeKeyword"
      @change-organization-ids="changeOrganizationIds"
      @change-scope-filter="changeScopeFilter"
      @change-stay-scope="changeStayScope"
      @change-admission-filter="changeAdmissionFilter"
      @refresh-filters="refreshFilters"
      @select-patient="selectPatient"
      @toggle-filter-panel="toggleFilterPanel"
      @open-large-screen="openPatientLargeScreen"
    />

    <div class="sa-workbench__operation">
      <div class="sa-operation-tabs">
        <button
          v-for="tab in resolvedTabs"
          :key="tab.key"
          type="button"
          class="sa-operation-tabs__item"
          :class="{ 'is-active': activeTabKey === tab.key }"
          @click="handleTabClick(tab.key)"
        >
          <span class="sa-operation-tabs__label">{{ tab.label }}</span>
        </button>
      </div>
      <PatientInfoBar
        v-if="selectedEncounterId"
        :patient="selectedPatientInfo"
        :doctor-name="selectedAttendingDoctorName"
        start-time-label="入院时间"
      />
      <div class="sa-operation-content">
        <div v-if="!selectedEncounterId" class="sa-operation-content__empty">
          <ElEmpty :description="mainEmptyDescription" />
        </div>
        <div v-else class="sa-operation-content__body">
          <!-- 手术站：执行 + 行内划价（校对随执行自动完成） -->
          <template v-if="stationKind === 'surgery' && activeTabKey === 'surgery-execute-pricing'">
            <div class="sa-execute-only">
              <OrderExecuteModule
                :patients="selectedModulePatients"
                surgery-workstation-mode
              />
            </div>
          </template>
          <template v-else-if="stationKind === 'surgery' && activeTabKey === 'surgery-fees'">
            <!-- 手术明细仍域过滤；开放完整预结算；住院总费用由 IF-IP-CDT-02 encounterTotals 回填 -->
            <div class="sa-fees-only">
              <CostDetailsModule
                :patients="selectedModulePatients"
                statistics-domain="surgery"
              />
            </div>
          </template>

          <!-- 麻醉站：开立 / 直接划价 / 发退药 / 费用 -->
          <template v-else-if="stationKind === 'anesthesia' && activeTabKey === 'anesthesia-apply'">
            <AnesthesiaApplyTab
              form-kind="ANESTHESIA"
              :encounter-id="selectedEncounterId"
              :patient-id="selectedPatientId"
              :admission-time="selectedAdmissionTime"
              :module-patient="selectedModulePatients[0] ?? null"
            />
          </template>
          <template
            v-else-if="stationKind === 'anesthesia' && activeTabKey === 'anesthesia-pricing'"
          >
            <!-- 麻醉直接划价：无父项；Charge 分轨 anesthesia-pricing -->
            <div class="sa-fees-only">
              <InpatientBillingModule
                :patients="selectedModulePatients"
                pricing-charge-source-enum="anesthesia-pricing"
                direct-pricing-only
              />
            </div>
          </template>
          <template v-else-if="stationKind === 'anesthesia' && activeTabKey === 'anesthesia-meds'">
            <!-- 麻醉药品 = 本患者全部汇总单/退药（无中西药与时段筛选；无待汇总） -->
            <DispenseSummaryModule
              :patients="selectedModulePatients"
              anesthesia-workstation-mode
            />
          </template>
          <template v-else-if="stationKind === 'anesthesia' && activeTabKey === 'anesthesia-fees'">
            <CostDetailsModule
              :patients="selectedModulePatients"
              statistics-domain="anesthesia"
              hide-clinical-pre-settle
            />
          </template>
          <ElEmpty v-else description="未知业务页签" />
        </div>
      </div>
    </div>

    <SurgeryAnesthPatientLargeScreen
      v-model="largeScreenVisible"
      :patients="displayedQueueRows"
      :selected-encounter-id="selectedEncounterId"
      :loading="queueLoading"
      :keyword="keyword"
      :station-title="largeScreenStationTitle"
      :station-fallback-name="largeScreenFallbackName"
      :brand-mark="largeScreenBrandMark"
      :shortcuts="largeScreenShortcuts"
      @select="handleLargeScreenSelect"
      @shortcut="handleLargeScreenShortcut"
      @search="handleLargeScreenSearch"
      @refresh="handleLargeScreenRefresh"
    />
  </div>
</template>

<style scoped>
.sa-workbench {
  display: flex;
  gap: 0;
  height: 100%;
  margin: 0;
  min-height: 0;
  overflow: hidden;
  padding: 0;
  position: relative;
  width: 100%;
}
.sa-workbench__operation {
  background: #fff;
  display: flex;
  flex: 1;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  min-width: 0;
}
.sa-operation-tabs {
  align-items: stretch;
  background: #fff;
  border-bottom: 1px solid var(--el-border-color);
  display: flex;
  flex-shrink: 0;
  flex-wrap: nowrap;
  min-height: 46px;
  overflow-x: auto;
  padding: 0 8px;
}
.sa-operation-tabs__item {
  align-items: center;
  background: transparent;
  border: 0;
  color: #4f5969;
  cursor: pointer;
  display: inline-flex;
  flex: 0 0 auto;
  font-size: 15px;
  font-weight: 500;
  height: 46px;
  justify-content: center;
  line-height: 1;
  margin: 0;
  min-width: 104px;
  padding: 0 14px;
  position: relative;
  white-space: nowrap;
}
.sa-operation-tabs__label {
  position: relative;
}
.sa-operation-tabs__item:hover {
  color: var(--el-color-primary);
}
.sa-operation-tabs__item.is-active {
  color: var(--el-color-primary);
}
.sa-operation-tabs__item.is-active::after {
  background: var(--el-color-primary);
  border-radius: 2px;
  bottom: 0;
  content: '';
  height: 2px;
  left: 50%;
  position: absolute;
  transform: translateX(-50%);
  width: 80px;
}
.sa-operation-content {
  background: #f3f5f8;
  flex: 1;
  min-height: 0;
  overflow: hidden;
  padding: 0;
}
.sa-operation-content__empty {
  align-items: center;
  display: flex;
  height: 100%;
  justify-content: center;
}
.sa-operation-content__body {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}
.sa-execute-only {
  background: #fff;
  display: flex;
  flex: 1;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}
.sa-execute-only > :deep(.execute-module) {
  flex: 1;
  min-height: 0;
}
.sa-fees-only {
  display: flex;
  flex: 1;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: auto;
}
.sa-stack {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 100%;
  overflow: auto;
  padding: 12px;
}
.sa-stack__block {
  background: #fff;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  min-height: 320px;
  overflow: hidden;
}
.sa-stack__title {
  background: #f7f8fa;
  border-bottom: 1px solid var(--el-border-color-lighter);
  color: var(--el-text-color-primary);
  flex-shrink: 0;
  font-size: 14px;
  font-weight: 600;
  padding: 10px 12px;
}
.sa-stack__block > :deep(.nurse-order-audit),
.sa-stack__block > :deep(.nurse-order-execute),
.sa-stack__block > :deep(*) {
  flex: 1;
  min-height: 0;
}
</style>
