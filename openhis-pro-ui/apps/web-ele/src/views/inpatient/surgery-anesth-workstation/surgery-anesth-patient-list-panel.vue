<script setup lang="ts">
/**
 * 手麻工作站左侧患者列表面板（布局/交互对齐护士站 PatientListPanel）。
 * 病区位 → 手麻科室勾选；任务分段 → 有手术|全部；在院范围 → 在院|离院（类预交金）；
 * 入院日 → 全部|今日入院（本地过滤，对齐住院医生站）。
 */
import type {
  SurgeryAnesthOrganizationOption,
  SurgeryAnesthStayScope,
  SurgeryAnesthWorkstationPatientQueueItemDto,
} from '#/api/inpatient/surgery-anesth-workstation/surgery-anesth-workstation.types';
import type {
  SurgeryAnesthAdmissionFilter,
  SurgeryAnesthScopeFilter,
} from './use-surgery-anesth-patient-queue';

import { computed } from 'vue';

import { DArrowLeft, DArrowRight, FullScreen, Refresh } from '@element-plus/icons-vue';

import { formatInsutypeCashierLabel } from '#/chs/constants/reconciliation';
import { isPatientAdmittedToday } from '#/utils/inpatient/is-patient-admitted-today';
import {
  formatInpatientAccountBalanceSecondaryText,
  formatNurseStationAccountBalance,
  resolveInpatientAccountBalanceLabel,
  resolveNurseStationPatientBalanceTone,
} from '#/views/inpatient/nurse-station/components/nurse-station-module-patient.types';

import { SURGERY_ANESTH_STAY_SCOPE } from './use-surgery-anesth-patient-queue';

defineOptions({ name: 'SurgeryAnesthPatientListPanel' });

const props = defineProps<{
  /** 顶部第二统计标签（如「手麻科室」）。 */
  orgStatLabel: string;
  /** scoped 分段按钮文案（手术站=有手术；麻醉站=已校）。 */
  scopedFilterLabel: string;
  keyword: string;
  scopeFilter: SurgeryAnesthScopeFilter;
  /** 在院范围：IN_HOSPITAL=在科；NOT_IN_HOSPITAL=已离院。 */
  stayScope: SurgeryAnesthStayScope;
  /** 入院日筛选：全部 / 今日入院（对齐医生站）。 */
  admissionFilter: SurgeryAnesthAdmissionFilter;
  orgOptions: SurgeryAnesthOrganizationOption[];
  selectedOrganizationIds: string[];
  filterPanelExpanded: boolean;
  queueRows: SurgeryAnesthWorkstationPatientQueueItemDto[];
  queueLoading: boolean;
  selectedEncounterId: string;
  totalPatientCount: number;
  surgeryAnesthOrgCount: number;
  hasNoOrgConfigured: boolean;
  emptyNoOrgDescription: string;
  emptyNoPatientDescription: string;
}>();

const emit = defineEmits<{
  changeKeyword: [value: string];
  changeOrganizationIds: [value: string[]];
  changeScopeFilter: [value: SurgeryAnesthScopeFilter];
  changeStayScope: [value: SurgeryAnesthStayScope];
  changeAdmissionFilter: [value: SurgeryAnesthAdmissionFilter];
  refreshFilters: [];
  selectPatient: [encounterId: string];
  toggleFilterPanel: [];
  openLargeScreen: [];
}>();

/** 空队列文案：今日入院筛空时与医生站同口径。 */
const emptyQueueDescription = computed(() => {
  if (props.hasNoOrgConfigured) {
    return props.emptyNoOrgDescription;
  }
  if (props.admissionFilter === 'today') {
    return '暂无今日入院患者';
  }
  return props.emptyNoPatientDescription;
});

/** 关键字输入。 */
function handleKeywordInput(value: string) {
  emit('changeKeyword', value);
}

/** 切到 scoped（有手术/已校）。 */
function handleSelectScoped() {
  emit('changeScopeFilter', 'scoped');
}

/** 切到全部患者。 */
function handleSelectAll() {
  emit('changeScopeFilter', 'all');
}

/** 切到在院（在科，不含待入科）。 */
function handleSelectInHospital() {
  emit('changeStayScope', SURGERY_ANESTH_STAY_SCOPE.IN_HOSPITAL);
}

/** 切到离院（已清床，类预交金查不在院）。 */
function handleSelectNotInHospital() {
  emit('changeStayScope', SURGERY_ANESTH_STAY_SCOPE.NOT_IN_HOSPITAL);
}

/** 切换全部 / 今日入院（本地过滤，对齐医生站）。 */
function handleChangeAdmissionFilter(value: SurgeryAnesthAdmissionFilter) {
  emit('changeAdmissionFilter', value);
}

/** 是否今日入院（卡片配色与角标）。 */
function isTodayAdmission(row: SurgeryAnesthWorkstationPatientQueueItemDto): boolean {
  return isPatientAdmittedToday(row);
}

/** 手麻科室勾选。 */
function handleOrgIdsChange(value: Array<string | number | boolean>) {
  emit(
    'changeOrganizationIds',
    value.map((item) => String(item)).filter((id) => id.length > 0),
  );
}

/** 折叠筛选。 */
function handleToggleFilterPanel() {
  emit('toggleFilterPanel');
}

/** 刷新。 */
function handleRefresh() {
  emit('refreshFilters');
}

/** 展开患者一览大屏（铺满手麻工作台）。 */
function handleOpenLargeScreen() {
  emit('openLargeScreen');
}

/** 点选卡片。 */
function handleCardClick(row: SurgeryAnesthWorkstationPatientQueueItemDto) {
  const id = String(row.encounterId ?? '').trim();
  if (!id) {
    return;
  }
  emit('selectPatient', id);
}

/** 床位未分。 */
function isBedUnassigned(bedName: string | undefined): boolean {
  return !bedName?.trim();
}

/** 就诊状态色调 class 后缀。 */
function resolveStatusTone(statusEnum: string | undefined): string {
  const code = String(statusEnum ?? '').trim();
  if (code === '2' || code === 'in-progress' || code === 'IN_PROGRESS') {
    return 'in-progress';
  }
  if (code === '3' || code === 'on-hold' || code === 'ON_HOLD') {
    return 'on-hold';
  }
  if (code === '1' || code === 'pending' || code === 'PENDING') {
    return 'pending';
  }
  if (code === '4' || code === 'completed' || code === 'COMPLETED') {
    return 'completed';
  }
  if (code === '0' || code === 'registered' || code === 'REGISTERED') {
    return 'registered';
  }
  return 'default';
}

/**
 * 费用性质后接职工医保/居民医保（对齐护士站卡片）。
 *
 * @param row 队列行
 */
function formatFeeMeta(row: SurgeryAnesthWorkstationPatientQueueItemDto): string {
  const fee = String(row.contractDisplay ?? '').trim();
  const category = formatInsutypeCashierLabel(row.insutype);
  if (fee && category) {
    return `${fee} · ${category}`;
  }
  return fee || category || '—';
}

/**
 * 诊断摘要展示（空则 —）。
 *
 * @param row 队列行
 */
function formatDiagnosis(row: SurgeryAnesthWorkstationPatientQueueItemDto): string {
  const text = String(row.diagnosisSummary ?? '').trim();
  return text || '—';
}

/**
 * 余额主文案。
 *
 * @param row 队列行
 */
function formatBalanceLabel(row: SurgeryAnesthWorkstationPatientQueueItemDto): string {
  return formatNurseStationAccountBalance({
    accountBalance: row.accountBalance,
    accountBalanceSummaryText: row.accountBalanceSummaryText,
    availableBalance: row.availableBalance,
  });
}

/**
 * 余额副文案。
 *
 * @param row 队列行
 */
function formatBalanceSubLabel(row: SurgeryAnesthWorkstationPatientQueueItemDto): string {
  return formatInpatientAccountBalanceSecondaryText({
    accountBalanceSubText: row.accountBalanceSubText,
  });
}

/**
 * 余额色调。
 *
 * @param row 队列行
 */
function resolveBalanceTone(row: SurgeryAnesthWorkstationPatientQueueItemDto): string {
  const balance = row.availableBalance ?? row.accountBalance;
  return resolveNurseStationPatientBalanceTone(balance, row.lowBalanceWarning);
}
</script>

<template>
  <div class="sa-workbench__patient">
    <div
      class="sa-top-bar rounded-sm border-b border-l border-r border-[var(--el-border-color-light)] bg-white"
    >
      <div class="sa-top-overview">
        <div class="sa-top-stats">
          <div class="sa-top-stat sa-top-stat--total">
            <div class="sa-top-stat__label">总人数</div>
            <div class="sa-top-stat__value">{{ totalPatientCount }}</div>
          </div>
          <div class="sa-top-stat sa-top-stat--org">
            <div class="sa-top-stat__label">{{ orgStatLabel }}</div>
            <div class="sa-top-stat__value">{{ surgeryAnesthOrgCount }}</div>
          </div>
        </div>
        <div class="sa-top-overview__right">
          <ElButton
            :icon="FullScreen"
            circle
            class="sa-top-overview__expand"
            title="展开患者大屏"
            @click.stop="handleOpenLargeScreen"
          />
        </div>
      </div>
    </div>

    <div class="sa-content">
      <div class="sa-search-bar">
        <div class="sa-search-bar__row">
          <ElInput
            :model-value="keyword"
            clearable
            size="small"
            placeholder="姓名/住院号模糊搜索"
            class="sa-search-bar__keyword"
            :disabled="hasNoOrgConfigured"
            @update:model-value="handleKeywordInput"
          />
          <ElButton
            :icon="Refresh"
            :loading="queueLoading"
            circle
            size="small"
            class="sa-search-bar__refresh"
            title="刷新"
            @click.stop="handleRefresh"
          />
        </div>
        <div class="sa-search-bar__row sa-search-bar__row--filters">
          <div class="sa-scope-seg" role="group" aria-label="在院范围">
            <button
              type="button"
              class="sa-scope-seg__item"
              :class="{
                'is-active': stayScope === SURGERY_ANESTH_STAY_SCOPE.IN_HOSPITAL,
              }"
              :disabled="hasNoOrgConfigured"
              @click.stop="handleSelectInHospital"
            >
              在院
            </button>
            <button
              type="button"
              class="sa-scope-seg__item"
              :class="{
                'is-active': stayScope === SURGERY_ANESTH_STAY_SCOPE.NOT_IN_HOSPITAL,
              }"
              :disabled="hasNoOrgConfigured"
              @click.stop="handleSelectNotInHospital"
            >
              离院
            </button>
          </div>
          <div class="sa-scope-seg" role="group" aria-label="手术门槛">
            <button
              type="button"
              class="sa-scope-seg__item"
              :class="{ 'is-active': scopeFilter === 'scoped' }"
              :disabled="hasNoOrgConfigured"
              @click.stop="handleSelectScoped"
            >
              {{ scopedFilterLabel }}
            </button>
            <button
              type="button"
              class="sa-scope-seg__item"
              :class="{ 'is-active': scopeFilter === 'all' }"
              :disabled="hasNoOrgConfigured"
              @click.stop="handleSelectAll"
            >
              全部
            </button>
          </div>
        </div>
        <div class="sa-admission-seg" role="group" aria-label="入院日筛选">
          <button
            type="button"
            class="sa-admission-seg__item"
            :class="{ 'is-active': admissionFilter === 'all' }"
            :disabled="hasNoOrgConfigured"
            @click.stop="handleChangeAdmissionFilter('all')"
          >
            全部
          </button>
          <button
            type="button"
            class="sa-admission-seg__item is-today"
            :class="{ 'is-active': admissionFilter === 'today' }"
            title="仅看今日入院患者"
            :disabled="hasNoOrgConfigured"
            @click.stop="handleChangeAdmissionFilter('today')"
          >
            今日入院
          </button>
        </div>
      </div>

      <div class="sa-content-body">
        <div class="sa-filter-panel" :class="{ 'is-collapsed': !filterPanelExpanded }">
          <div class="sa-filter-panel__toolbar">
            <ElButton
              link
              type="primary"
              :title="filterPanelExpanded ? '收起手麻科室' : '展开手麻科室'"
              @click.stop="handleToggleFilterPanel"
            >
              <ElIcon>
                <component :is="filterPanelExpanded ? DArrowLeft : DArrowRight" />
              </ElIcon>
            </ElButton>
          </div>
          <div v-show="filterPanelExpanded" class="sa-filter-panel__body">
            <div class="sa-filter-block">
              <div class="sa-filter-block__title">手麻科室</div>
              <ElCheckboxGroup
                :model-value="selectedOrganizationIds"
                class="sa-filter-group flex flex-col gap-2"
                :disabled="hasNoOrgConfigured"
                @update:model-value="handleOrgIdsChange"
              >
                <ElCheckbox
                  v-for="item in orgOptions"
                  :key="String(item.value)"
                  :label="String(item.value)"
                >
                  {{ item.label || item.value }}
                </ElCheckbox>
              </ElCheckboxGroup>
              <ElEmpty
                v-if="orgOptions.length === 0"
                :image-size="54"
                description="未配置手麻科室"
              />
            </div>
          </div>
        </div>
        <div class="sa-content-divider"></div>
        <div class="sa-main">
          <div v-loading="queueLoading" class="sa-patient-panel">
            <div class="sa-table">
              <template v-if="queueRows.length > 0">
                <div class="sa-card-list">
                  <div
                    v-for="row in queueRows"
                    :key="String(row.encounterId)"
                    class="sa-patient-card"
                    :class="{
                      'is-selected': String(row.encounterId) === selectedEncounterId,
                      'is-today-admission': isTodayAdmission(row),
                    }"
                    @click="handleCardClick(row)"
                  >
                    <div class="sa-patient-card__line1">
                      <div class="sa-patient-card__name-block">
                        <div class="sa-patient-card__name-row">
                          <span class="sa-patient-card__name">{{
                            row.patientName || '—'
                          }}</span>
                          <span
                            v-if="isTodayAdmission(row)"
                            class="sa-patient-card__today-badge"
                            title="今日入院"
                          >
                            今日
                          </span>
                          <span class="sa-patient-card__meta"
                            >{{ row.genderEnumText || '—' }} /
                            {{ row.ageText || '—' }} · {{ formatFeeMeta(row) }}</span
                          >
                        </div>
                        <div class="sa-patient-card__sub-row">
                          <span class="sa-patient-card__status-group">
                            <span
                              class="sa-patient-card__status"
                              :class="`is-${resolveStatusTone(row.statusEnum)}`"
                            >
                              {{ row.statusEnumText || '—' }}
                            </span>
                            <span class="sa-patient-card__busno"
                              >住院号 {{ row.encounterBusNo || '—' }}</span
                            >
                          </span>
                          <span class="sa-patient-card__balance-wrap">
                            <span class="sa-patient-card__balance-main">
                              <span class="sa-patient-card__balance-label">{{
                                resolveInpatientAccountBalanceLabel()
                              }}</span>
                              <span
                                class="sa-patient-card__balance-value"
                                :class="`is-${resolveBalanceTone(row)}`"
                              >
                                {{ formatBalanceLabel(row) }}
                              </span>
                            </span>
                            <span
                              v-if="formatBalanceSubLabel(row)"
                              class="sa-patient-card__balance-sub truncate"
                              :title="formatBalanceSubLabel(row)"
                            >
                              {{ formatBalanceSubLabel(row) }}
                            </span>
                          </span>
                        </div>
                      </div>
                    </div>
                    <div class="sa-patient-card__diag">
                      <span class="sa-patient-card__diag-label">诊断：</span>
                      <span
                        class="sa-patient-card__diag-text truncate"
                        :title="formatDiagnosis(row)"
                      >
                        {{ formatDiagnosis(row) }}
                      </span>
                    </div>
                    <div class="sa-patient-card__line2">
                      <div class="sa-patient-card__location truncate">
                        <span class="sa-patient-card__loc-ward">{{
                          row.wardName || '—'
                        }}</span>
                        <span class="sa-patient-card__location-sep">|</span>
                        <span class="sa-patient-card__loc-room">{{
                          row.houseName || '—'
                        }}</span>
                        <span class="sa-patient-card__location-sep">|</span>
                        <span
                          class="sa-patient-card__bed"
                          :class="{ 'is-unassigned': isBedUnassigned(row.bedName) }"
                        >
                          {{ row.bedName?.trim() || '未分床' }}
                        </span>
                      </div>
                      <div
                        v-if="row.attendingDoctorName || row.primaryNurseName"
                        class="sa-patient-card__staff truncate"
                        :title="`${row.attendingDoctorName || '—'} / ${row.primaryNurseName || '—'}`"
                      >
                        {{ row.attendingDoctorName || '—' }} /
                        {{ row.primaryNurseName || '—' }}
                      </div>
                    </div>
                  </div>
                </div>
              </template>
              <template v-else-if="!queueLoading">
                <div class="flex min-h-80 items-center justify-center">
                  <ElEmpty :description="emptyQueueDescription" />
                </div>
              </template>
              <template v-else>
                <div class="sa-table__loading-placeholder"></div>
              </template>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.sa-workbench__patient {
  background: #fff;
  border-right: 1px solid var(--el-border-color);
  display: flex;
  flex: 0 0 22%;
  flex-direction: column;
  flex-shrink: 0;
  height: 100%;
  min-height: 0;
  min-width: 320px;
  width: 22%;
}
.sa-top-overview {
  align-items: center;
  display: flex;
  height: 100%;
  justify-content: space-between;
  width: 100%;
}
.sa-top-overview__right {
  align-items: center;
  display: flex;
  flex-shrink: 0;
  margin-left: 4px;
}
.sa-top-overview__expand {
  flex-shrink: 0;
}
.sa-top-bar {
  align-items: center;
  box-sizing: border-box;
  display: flex;
  height: 47px;
  padding: 0 8px;
}
.sa-top-stats {
  display: flex;
  flex: 1;
  gap: 0;
  min-width: 0;
}
.sa-top-stat {
  align-items: center;
  display: flex;
  flex: 1 1 0;
  justify-content: space-between;
  min-width: 0;
  padding: 0 12px;
}
.sa-top-stat + .sa-top-stat {
  border-left: 1px solid var(--el-border-color-lighter);
}
.sa-top-stat__label {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1;
}
.sa-top-stat__value {
  font-size: 22px;
  font-weight: 700;
  line-height: 1;
}
.sa-top-stat--total .sa-top-stat__value {
  color: var(--el-color-primary);
}
.sa-top-stat--org .sa-top-stat__value {
  color: #0284c7;
}
.sa-content {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}
.sa-content-body {
  display: flex;
  flex: 1;
  gap: 8px;
  min-height: 0;
}
.sa-filter-panel {
  display: flex;
  flex: 0 0 104px;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 6px 0 6px 6px;
}
.sa-filter-panel.is-collapsed {
  flex: 0 0 36px;
  overflow: visible;
  padding: 6px 2px;
}
.sa-filter-panel__toolbar {
  display: flex;
  flex-shrink: 0;
  justify-content: flex-end;
  margin-bottom: 6px;
}
.sa-filter-panel.is-collapsed .sa-filter-panel__toolbar {
  justify-content: center;
  margin-bottom: 0;
}
.sa-filter-panel__body {
  flex: 1;
  min-height: 0;
  overflow: auto;
}
.sa-filter-block {
  margin-bottom: 10px;
}
.sa-filter-group {
  padding-left: 4px;
}
.sa-filter-block__title {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}
.sa-content-divider {
  background: var(--el-border-color-lighter);
  margin: 8px 0;
  width: 1px;
}
.sa-main {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}
.sa-patient-panel {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}
.sa-search-bar {
  background: #f7f8fa;
  border-bottom: 1px solid var(--el-border-color-lighter);
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 8px;
}
.sa-search-bar__row {
  align-items: center;
  display: flex;
  gap: 8px;
  min-width: 0;
}
.sa-search-bar__keyword {
  flex: 1;
  min-width: 0;
}
.sa-search-bar__refresh {
  flex-shrink: 0;
}
.sa-search-bar__row--filters {
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.sa-scope-seg {
  background: #fff;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  display: flex;
  flex: 1;
  height: 28px;
  min-width: 0;
  overflow: hidden;
}
.sa-scope-seg__item {
  align-items: center;
  background: transparent;
  border: 0;
  border-right: 1px solid var(--el-border-color-lighter);
  color: #606266;
  cursor: pointer;
  display: inline-flex;
  flex: 1;
  font-size: 12px;
  justify-content: center;
  line-height: 1;
  margin: 0;
  min-width: 0;
  padding: 0 4px;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
  white-space: nowrap;
}
.sa-scope-seg__item:last-child {
  border-right: 0;
}
.sa-scope-seg__item:hover:not(.is-active):not(:disabled) {
  background: #f0f2f5;
  color: var(--el-color-primary);
}
.sa-scope-seg__item.is-active {
  background: var(--el-color-primary);
  color: #fff;
  font-weight: 600;
}
.sa-scope-seg__item:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}
/** 入院日筛选：对齐医生站 全部 / 今日入院 */
.sa-admission-seg {
  display: flex;
  flex-shrink: 0;
  overflow: hidden;
  width: 100%;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  background: #fff;
}
.sa-admission-seg__item {
  flex: 1;
  height: 28px;
  margin: 0;
  padding: 0 8px;
  font-size: 12px;
  line-height: 1;
  color: var(--el-text-color-regular);
  cursor: pointer;
  background: #fff;
  border: 0;
  border-right: 1px solid var(--el-border-color);
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
}
.sa-admission-seg__item:last-child {
  border-right: 0;
}
.sa-admission-seg__item:hover:not(.is-active):not(:disabled) {
  color: var(--el-color-primary);
  background: #f0f2f5;
}
.sa-admission-seg__item.is-active {
  font-weight: 600;
  color: #fff;
  background: var(--el-color-primary);
}
.sa-admission-seg__item.is-today:hover:not(.is-active):not(:disabled) {
  color: #047857;
  background: #ecfdf5;
}
.sa-admission-seg__item.is-today.is-active {
  color: #fff;
  background: #059669;
}
.sa-admission-seg__item:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}
.sa-patient-card__today-badge {
  background: #d1fae5;
  border-radius: 4px;
  color: #047857;
  flex-shrink: 0;
  font-size: 10px;
  font-weight: 700;
  line-height: 1;
  padding: 2px 4px;
}
.sa-table {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}
.sa-table__loading-placeholder {
  min-height: 320px;
}
.sa-card-list {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 6px;
}
.sa-patient-card {
  border: 1px solid #e5e7eb;
  border-radius: 12px;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  margin-bottom: 6px;
  min-height: 96px;
  padding: 6px 10px 5px;
  transition:
    background-color 0.2s ease,
    border-color 0.2s ease,
    box-shadow 0.2s ease;
}
.sa-patient-card__line1,
.sa-patient-card__line2 {
  align-items: center;
  display: flex;
  gap: 8px;
}
.sa-patient-card__line1 {
  align-items: flex-start;
  border-bottom: 1px dashed #cdd5e1;
  margin-bottom: 4px;
  min-width: 0;
  padding: 4px 0 8px;
}
.sa-patient-card__name-block {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}
.sa-patient-card__name-row {
  align-items: center;
  display: flex;
  gap: 8px;
  min-width: 0;
}
.sa-patient-card__sub-row {
  align-items: center;
  display: flex;
  font-size: 12px;
  justify-content: space-between;
  line-height: 1.35;
  min-width: 0;
}
.sa-patient-card__status-group {
  align-items: center;
  display: inline-flex;
  flex-shrink: 0;
  gap: 6px;
}
.sa-patient-card__status {
  flex-shrink: 0;
  font-weight: 600;
}
.sa-patient-card__status.is-registered {
  color: var(--el-color-info);
}
.sa-patient-card__status.is-in-progress {
  color: var(--el-color-success);
}
.sa-patient-card__status.is-on-hold,
.sa-patient-card__status.is-pending {
  color: var(--el-color-warning);
}
.sa-patient-card__status.is-completed {
  color: var(--el-color-primary);
}
.sa-patient-card__status.is-default {
  color: var(--el-text-color-secondary);
}
.sa-patient-card__name {
  color: var(--el-text-color-primary);
  flex-shrink: 0;
  font-size: 14px;
  font-weight: 700;
  line-height: 1.2;
}
.sa-patient-card__meta {
  color: #6b7280;
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 400;
  margin-left: auto;
}
.sa-patient-card__busno {
  color: var(--el-text-color-secondary);
  flex-shrink: 0;
  font-size: 12px;
}
.sa-patient-card__balance-wrap {
  align-items: flex-end;
  display: inline-flex;
  flex-direction: column;
  gap: 2px;
  margin-left: auto;
  max-width: 46%;
  min-width: 0;
}
.sa-patient-card__balance-main {
  align-items: baseline;
  display: inline-flex;
  gap: 4px;
  min-width: 0;
}
.sa-patient-card__balance-label {
  color: #6b7280;
  flex-shrink: 0;
  font-size: 12px;
}
.sa-patient-card__balance-value {
  color: var(--el-text-color-primary);
  font-size: 12px;
  font-weight: 700;
}
.sa-patient-card__balance-value.is-warning,
.sa-patient-card__balance-value.is-danger {
  color: var(--el-color-danger);
}
.sa-patient-card__balance-sub {
  color: #9ca3af;
  font-size: 11px;
  max-width: 100%;
}
.sa-patient-card__diag {
  align-items: center;
  color: #4b5563;
  display: flex;
  font-size: 12px;
  gap: 4px;
  line-height: 1.35;
  min-width: 0;
  padding: 2px 0 4px;
}
.sa-patient-card__diag-label {
  color: #6b7280;
  flex-shrink: 0;
}
.sa-patient-card__diag-text {
  color: var(--el-text-color-primary);
  flex: 1;
  font-weight: 600;
  min-width: 0;
}
.sa-patient-card__line2 {
  color: #6b7280;
  font-size: 12px;
  justify-content: space-between;
  margin-top: auto;
  padding-top: 2px;
}
.sa-patient-card__location {
  align-items: center;
  color: var(--el-text-color-primary);
  display: flex;
  flex: 1;
  font-weight: 600;
  gap: 4px;
  min-width: 0;
}
.sa-patient-card__location-sep {
  color: #9ca3af;
  font-weight: 400;
}
.sa-patient-card__loc-ward,
.sa-patient-card__loc-room {
  font-weight: 700;
}
.sa-patient-card__staff {
  color: #6b7280;
  flex-shrink: 0;
  font-size: 11px;
  max-width: 42%;
  text-align: right;
}
.sa-patient-card__bed {
  color: var(--el-color-primary);
  font-weight: 800;
}
.sa-patient-card__bed.is-unassigned {
  color: #e6a23c;
  font-weight: 800;
}
.sa-patient-card:hover {
  background: rgb(249 250 251 / 50%);
  border-color: rgb(59 130 246 / 30%);
}
.sa-patient-card.is-today-admission {
  background: linear-gradient(90deg, #ecfdf5 0%, #fff 32%);
  border-color: #a7f3d0;
  box-shadow: inset 3px 0 0 #10b981;
}
.sa-patient-card.is-today-admission:hover {
  background: linear-gradient(90deg, #ecfdf5 0%, rgb(249 250 251 / 80%) 40%);
  border-color: #6ee7b7;
  box-shadow: inset 3px 0 0 #10b981;
}
.sa-patient-card.is-selected {
  background: rgb(59 130 246 / 5%);
  border-color: var(--el-color-primary);
  box-shadow: 0 1px 2px rgb(15 23 42 / 8%);
}
.sa-patient-card.is-selected.is-today-admission {
  background: linear-gradient(90deg, #ecfdf5 0%, rgb(59 130 246 / 6%) 40%);
  border-color: var(--el-color-primary);
  box-shadow:
    inset 3px 0 0 #10b981,
    0 1px 2px rgb(15 23 42 / 8%);
}
</style>
