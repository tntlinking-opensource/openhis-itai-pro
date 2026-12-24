<script setup lang="ts">
import type { PatientAdmissionFilter, PatientTaskFilter } from './patient-list-panel.context';

import { inject, toRef } from 'vue';

import { DArrowLeft, DArrowRight, FullScreen, Refresh } from '@element-plus/icons-vue';

import { formatInsutypeCashierLabel } from '#/chs/constants/reconciliation';

import {
  encounterStatusToNurseStationLabel,
  isPatientAdmittedToday,
} from '../services/map-inpatient-nurse-station-api';
import {
  formatInpatientAccountBalanceSecondaryText,
  formatNurseStationAccountBalance,
  resolveInpatientAccountBalanceLabel,
  resolveNurseStationPatientBalanceTone,
  resolveNurseStationPatientStatusTone,
} from './nurse-station-module-patient.types';
import { nurseStationPatientListPanelContextKey } from './patient-list-panel.context';

defineOptions({
  name: 'InpatientNurseStationPatientListPanel',
});

const injectedContext = inject(nurseStationPatientListPanelContextKey);
if (!injectedContext) {
  throw new Error('PatientListPanel context not provided');
}
const context = injectedContext;

/** 队列副标题：费用性质后接职工医保/居民医保 */
function formatFeeMeta(row: { feeType?: string; insutype?: string }) {
  const fee = (row.feeType ?? '').trim();
  const category = formatInsutypeCashierLabel(row.insutype);
  if (fee && category) {
    return `${fee} · ${category}`;
  }
  return fee || category || '—';
}
const {
  admissionFilter,
  admissionOptions,
  availableWards,
  changeAdmissionFilter,
  changeKeyword,
  changeRegionIds,
  changeStatusFilters,
  changeTodayAdmissionOnly,
  changeWardIds,
  filterPanelExpanded,
  filteredPatients,
  keyword,
  queueLoading,
  onPatientCardDblClick,
  onPatientDragEnd,
  onPatientDragStart,
  openPatientLargeScreen,
  pendingAuditCount,
  pendingExecuteCount,
  regionNameByIdRecord,
  selectedRegionIds,
  selectedWardIds,
  statusFilters,
  statusOptions,
  todayAdmissionOnly,
  toggleFilterPanel,
  togglePatientCardSelection,
  togglePatientSelection,
  toggleSelectAllFilteredPatients,
  allFilteredPatientsSelected,
  filteredPatientsIndeterminate,
  selectionPolicy,
  totalPatientCount,
  wardNameByIdRecord,
} = context;
/** 病区选项来自接口，保持 Ref 以在树加载后更新勾选列表。 */
const regionOptions = toRef(context, 'regionOptions');

/** 姓名/病区/床号搜索词变更后拉取队列。 */
function handleKeywordInput(value: string) {
  changeKeyword(value);
}

/** 选「全部」：清空任务筛选 */
function handleSelectAllTasks() {
  changeStatusFilters([]);
}

/** 切换待校对 / 待执行（可多选；都关掉则回全部） */
function handleToggleTaskFilter(value: PatientTaskFilter) {
  const current = statusFilters.value.filter(
    (item) => item === 'pending-audit' || item === 'pending-execute',
  );
  const next = current.includes(value)
    ? current.filter((item) => item !== value)
    : [...current, value];
  changeStatusFilters(next);
}

/** 切换入科状态筛选并拉取队列。 */
function handleAdmissionFilterChange(value: PatientAdmissionFilter) {
  changeAdmissionFilter(value);
}

/** 切换「今日入院」本地筛选（不重拉队列）。 */
function handleToggleTodayAdmission() {
  changeTodayAdmissionOnly(!todayAdmissionOnly.value);
}

/** 病区勾选变化后拉取队列。 */
function handleRegionIdsChange(value: string[]) {
  changeRegionIds(value);
}

/** 病房勾选变化后拉取队列。 */
function handleWardIdsChange(value: string[]) {
  changeWardIds(value);
}

/** 切换病区/病房筛选区显隐。 */
function handleToggleFilterPanel() {
  toggleFilterPanel();
}

/** 重置筛选并拉取队列。 */
function handleRefreshFilters() {
  void context.refreshPatientFilters();
}

/** 展开患者一览大屏（由工作台根层渲染，铺满工作站）。 */
function handleOpenLargeScreen() {
  openPatientLargeScreen();
}

/** 卡片点击切换患者选中。 */
function handleCardClick(id: string) {
  togglePatientCardSelection(id);
}

/** 双击卡片打开患者体征卡。 */
function handleCardDblClick(patient: (typeof filteredPatients.value)[number]) {
  onPatientCardDblClick(patient);
}

/** 勾选框选择变化后同步到父层。 */
function handleCheckboxChange(id: string, value: boolean) {
  togglePatientSelection(id, value);
}

/** 全选/取消全选当前筛选队列。 */
function handleSelectAllChange(value: boolean) {
  toggleSelectAllFilteredPatients(value);
}

/** 开始拖拽患者卡片并上抛给父层组装载荷。 */
function handlePatientDragStart(
  event: DragEvent,
  patient: (typeof filteredPatients.value)[number],
) {
  onPatientDragStart(event, patient);
}

/** 结束拖拽后通知父层清理拖拽预览。 */
function handlePatientDragEnd() {
  onPatientDragEnd();
}

/** 是否尚未分床（无床位展示名） */
function isBedUnassigned(bedNo: string | undefined): boolean {
  return !bedNo?.trim();
}

/** 患者卡片护理级别展示名（读模型 nursingLevelName；未开立时不展示） */
function formatPatientNursingLevelLabel(row: (typeof filteredPatients.value)[number]): string {
  return (row.level ?? '').trim();
}

/** 患者卡片就诊状态展示文案 */
function formatPatientStatusLabel(row: (typeof filteredPatients.value)[number]): string {
  return encounterStatusToNurseStationLabel(row.statusEnum, row.statusEnumText);
}

/** 患者卡片预交金余额展示文案 */
function formatPatientBalanceLabel(row: (typeof filteredPatients.value)[number]): string {
  return formatNurseStationAccountBalance(row);
}

/** 患者卡片预交金余额副文案 */
function formatPatientBalanceSubLabel(
  row: (typeof filteredPatients.value)[number],
): string | undefined {
  return formatInpatientAccountBalanceSecondaryText(row);
}

/** 患者卡片余额区域标签 */
function formatPatientBalanceFieldLabel(row: (typeof filteredPatients.value)[number]): string {
  return resolveInpatientAccountBalanceLabel(row);
}

/** 患者卡片就诊状态色调 */
function resolvePatientStatusTone(row: (typeof filteredPatients.value)[number]): string {
  return resolveNurseStationPatientStatusTone(row.statusEnum);
}

/** 患者卡片余额色调 */
function resolvePatientBalanceTone(row: (typeof filteredPatients.value)[number]): string {
  const balance = row.availableBalance ?? row.accountBalance;
  return resolveNurseStationPatientBalanceTone(balance, row.lowBalanceWarning);
}

/** 是否今日入院（卡片配色与角标） */
function isTodayAdmission(row: (typeof filteredPatients.value)[number]): boolean {
  return isPatientAdmittedToday(row);
}
</script>

<template>
  <div class="nurse-workbench__patient">
    <div
      class="nurse-top-bar rounded-sm border-b border-l border-r border-[var(--el-border-color-light)] bg-white"
    >
      <div class="nurse-top-overview">
        <div class="nurse-top-stats">
          <div class="nurse-top-stat nurse-top-stat--total">
            <div class="nurse-top-stat__label">总人数</div>
            <div class="nurse-top-stat__value">{{ totalPatientCount }}</div>
          </div>
          <div class="nurse-top-stat nurse-top-stat--audit">
            <div class="nurse-top-stat__label">待校对</div>
            <div class="nurse-top-stat__value">{{ pendingAuditCount }}</div>
          </div>
          <div class="nurse-top-stat nurse-top-stat--execute">
            <div class="nurse-top-stat__label">待执行</div>
            <div class="nurse-top-stat__value">{{ pendingExecuteCount }}</div>
          </div>
        </div>
        <div class="nurse-top-overview__right">
          <ElButton
            :icon="FullScreen"
            circle
            class="nurse-top-overview__expand"
            title="展开患者大屏"
            @click.stop="handleOpenLargeScreen"
          />
        </div>
      </div>
    </div>

    <div class="nurse-content">
      <div class="nurse-search-bar">
        <div class="nurse-search-bar__row">
          <ElInput
            :model-value="keyword"
            clearable
            size="small"
            placeholder="姓名/病区/床号模糊搜索"
            class="nurse-search-bar__keyword"
            @update:model-value="handleKeywordInput"
          />
          <ElButton
            :icon="Refresh"
            :loading="queueLoading"
            circle
            size="small"
            class="nurse-search-bar__refresh"
            title="刷新"
            @click.stop="handleRefreshFilters"
          />
        </div>
        <div class="nurse-search-bar__row nurse-search-bar__row--filters">
          <ElSelect
            :model-value="admissionFilter"
            size="small"
            class="nurse-search-bar__admission"
            @update:model-value="handleAdmissionFilterChange"
          >
            <ElOption
              v-for="item in admissionOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </ElSelect>
          <div class="nurse-task-seg" role="group" aria-label="任务筛选">
            <button
              type="button"
              class="nurse-task-seg__item"
              :class="{ 'is-active': statusFilters.length === 0 }"
              @click.stop="handleSelectAllTasks"
            >
              全部
            </button>
            <button
              v-for="item in statusOptions"
              :key="item.value"
              type="button"
              class="nurse-task-seg__item"
              :class="{ 'is-active': statusFilters.includes(item.value) }"
              @click.stop="handleToggleTaskFilter(item.value)"
            >
              {{ item.label }}
            </button>
          </div>
          <button
            type="button"
            class="nurse-today-toggle"
            :class="{ 'is-active': todayAdmissionOnly }"
            title="仅看今日入院患者，可与待校对/待执行叠加"
            @click.stop="handleToggleTodayAdmission"
          >
            今日入院
          </button>
        </div>
      </div>
      <div class="nurse-content-body">
        <div class="nurse-filter-panel" :class="{ 'is-collapsed': !filterPanelExpanded }">
          <div class="nurse-filter-panel__toolbar">
            <ElButton
              link
              type="primary"
              :title="filterPanelExpanded ? '收起病区/病房' : '展开病区/病房'"
              @click.stop="handleToggleFilterPanel"
            >
              <ElIcon>
                <component :is="filterPanelExpanded ? DArrowLeft : DArrowRight" />
              </ElIcon>
            </ElButton>
          </div>
          <div v-show="filterPanelExpanded" class="nurse-filter-panel__body">
            <div class="nurse-filter-block">
              <div class="nurse-filter-block__title">病区</div>
              <ElCheckboxGroup
                :model-value="selectedRegionIds"
                class="nurse-filter-group flex flex-col gap-2"
                @update:model-value="handleRegionIdsChange"
              >
                <ElCheckbox v-for="item in regionOptions" :key="item.id" :label="item.id">
                  {{ item.name }}
                </ElCheckbox>
              </ElCheckboxGroup>
            </div>
            <div class="nurse-filter-block">
              <div class="nurse-filter-block__title">病房</div>
              <ElCheckboxGroup
                :model-value="selectedWardIds"
                class="nurse-filter-group flex flex-col gap-2"
                @update:model-value="handleWardIdsChange"
              >
                <ElCheckbox v-for="item in availableWards" :key="item.id" :label="item.id">
                  {{ item.name }}
                </ElCheckbox>
              </ElCheckboxGroup>
              <ElEmpty
                v-if="availableWards.length === 0"
                :image-size="54"
                description="请先选择病区"
              />
            </div>
          </div>
        </div>
        <div class="nurse-content-divider"></div>
        <div class="nurse-main">
          <div v-loading="queueLoading" class="nurse-patient-panel">
            <div class="nurse-table">
              <!-- 有数据时始终挂载卡片：loading 只遮罩，避免定时/搜索刷新拆掉列表闪一下 -->
              <template v-if="filteredPatients.length > 0">
                <div
                  v-if="selectionPolicy === 'multiple'"
                  class="nurse-select-all"
                  @click.stop
                >
                  <ElCheckbox
                    :model-value="allFilteredPatientsSelected"
                    :indeterminate="filteredPatientsIndeterminate"
                    @change="(value: boolean) => handleSelectAllChange(value)"
                  >
                    全选
                  </ElCheckbox>
                  <span class="nurse-select-all__count"
                    >{{ filteredPatients.length }} 人</span
                  >
                </div>
                <div class="nurse-card-list">
                  <div
                    v-for="row in filteredPatients"
                    :key="row.id"
                    class="nurse-patient-card nurse-patient-card--draggable"
                    :class="{
                      'is-selected': row.selected,
                      'is-pending-audit': row.pendingAudit > 0,
                      'is-pending-execute': row.pendingExecute > 0,
                      'is-today-admission': isTodayAdmission(row),
                    }"
                    title="按住拖动到右侧「入出转管理」床位图，在目标床位上松开以分床或换床"
                    draggable="true"
                    @dragstart="handlePatientDragStart($event, row)"
                    @dragend="handlePatientDragEnd"
                    @click="handleCardClick(row.id)"
                    @dblclick.stop="handleCardDblClick(row)"
                  >
                    <div class="nurse-patient-card__line1">
                      <ElCheckbox
                        v-model="row.selected"
                        @click.stop
                        @mousedown.stop
                        @change="(value: boolean) => handleCheckboxChange(row.id, value)"
                      />
                      <div class="nurse-patient-card__name-block">
                        <div class="nurse-patient-card__name-row">
                          <span class="nurse-patient-card__name">{{ row.name }}</span>
                          <span class="nurse-patient-card__meta"
                            >{{ row.gender }} / {{ row.age }}岁 · {{ formatFeeMeta(row) }}</span
                          >
                        </div>
                        <div class="nurse-patient-card__sub-row">
                          <span class="nurse-patient-card__status-group">
                            <span
                              class="nurse-patient-card__status"
                              :class="`is-${resolvePatientStatusTone(row)}`"
                            >
                              {{ formatPatientStatusLabel(row) }}
                            </span>
                            <span
                              v-if="formatPatientNursingLevelLabel(row)"
                              class="nurse-patient-card__level truncate"
                              :title="formatPatientNursingLevelLabel(row)"
                            >
                              {{ formatPatientNursingLevelLabel(row) }}
                            </span>
                            <span
                              v-if="isTodayAdmission(row)"
                              class="nurse-patient-card__today-badge"
                              title="今日入院"
                            >
                              今日
                            </span>
                          </span>
                          <span class="nurse-patient-card__balance-wrap">
                            <span class="nurse-patient-card__balance-main">
                              <span class="nurse-patient-card__balance-label">{{
                                formatPatientBalanceFieldLabel(row)
                              }}</span>
                              <span
                                class="nurse-patient-card__balance-value"
                                :class="`is-${resolvePatientBalanceTone(row)}`"
                              >
                                {{ formatPatientBalanceLabel(row) }}
                              </span>
                            </span>
                            <span
                              v-if="formatPatientBalanceSubLabel(row)"
                              class="nurse-patient-card__balance-sub truncate"
                              :title="formatPatientBalanceSubLabel(row)"
                            >
                              {{ formatPatientBalanceSubLabel(row) }}
                            </span>
                          </span>
                        </div>
                      </div>
                    </div>
                    <div class="nurse-patient-card__diag">
                      <span class="nurse-patient-card__diag-label">诊断：</span>
                      <span class="nurse-patient-card__diag-text truncate" :title="row.diagnosis">
                        {{ row.diagnosis }}
                      </span>
                    </div>
                    <div class="nurse-patient-card__line2">
                      <div class="nurse-patient-card__location truncate">
                        <span class="nurse-patient-card__loc-ward">{{
                          regionNameByIdRecord[row.regionId] || '-'
                        }}</span>
                        <span class="nurse-patient-card__location-sep">|</span>
                        <span class="nurse-patient-card__loc-room">{{
                          wardNameByIdRecord[row.wardId] || '-'
                        }}</span>
                        <span class="nurse-patient-card__location-sep">|</span>
                        <span
                          class="nurse-patient-card__bed"
                          :class="{ 'is-unassigned': isBedUnassigned(row.bedNo) }"
                        >
                          {{ row.bedNo?.trim() || '未分床' }}
                        </span>
                      </div>
                      <div class="nurse-patient-card__tasks">
                        <span
                          class="nurse-patient-card__task nurse-patient-card__audit"
                          :class="{ 'is-on': row.pendingAudit > 0 }"
                          :title="`待校对 ${row.pendingAudit}`"
                        >
                          校 <b>{{ row.pendingAudit }}</b>
                        </span>
                        <span
                          class="nurse-patient-card__task nurse-patient-card__execute"
                          :class="{ 'is-on': row.pendingExecute > 0 }"
                          :title="`待执行 ${row.pendingExecute}`"
                        >
                          执 <b>{{ row.pendingExecute }}</b>
                        </span>
                      </div>
                    </div>
                  </div>
                </div>
              </template>
              <template v-else-if="!queueLoading">
                <div class="flex min-h-80 items-center justify-center">
                  <ElEmpty description="暂无符合条件的患者" />
                </div>
              </template>
              <!-- 加载中且尚无数据：占位保证 v-loading 有可视区域；有数据时不拆列表 -->
              <template v-else>
                <div class="nurse-table__loading-placeholder"></div>
              </template>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.nurse-workbench__patient {
  background: #fff;
  border-right: 1px solid var(--el-border-color);
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  width: 22%;
}
.nurse-top-overview {
  align-items: center;
  display: flex;
  height: 100%;
  justify-content: space-between;
  width: 100%;
}
.nurse-top-bar {
  align-items: center;
  box-sizing: border-box;
  display: flex;
  height: 47px;
  padding: 0 8px;
}
.nurse-top-overview__right {
  align-items: center;
  display: flex;
  flex-shrink: 0;
  margin-left: 4px;
  min-width: 0;
}

.nurse-top-overview__expand {
  flex-shrink: 0;
}
.nurse-top-stats {
  display: flex;
  flex: 1;
  gap: 0;
  min-width: 0;
}
.nurse-top-stat {
  align-items: center;
  display: flex;
  flex: 1 1 0;
  justify-content: space-between;
  min-width: 0;
  padding: 0 12px;
}
.nurse-top-stat + .nurse-top-stat {
  border-left: 1px solid var(--el-border-color-lighter);
}
.nurse-top-stat__label {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1;
}
.nurse-top-stat__value {
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 0;
  line-height: 1;
}
.nurse-top-stat--total .nurse-top-stat__value {
  color: var(--el-color-primary);
}
.nurse-top-stat--audit .nurse-top-stat__value {
  color: #e6a23c;
}
.nurse-top-stat--execute .nurse-top-stat__value {
  color: #0284c7;
}
.nurse-content {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}
.nurse-content-body {
  display: flex;
  flex: 1;
  gap: 8px;
  min-height: 0;
}
.nurse-filter-panel {
  display: flex;
  flex: 0 0 104px;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 6px 0 6px 6px;
}
.nurse-filter-panel.is-collapsed {
  flex: 0 0 36px;
  overflow: visible;
  padding: 6px 2px;
}
.nurse-filter-panel__toolbar {
  display: flex;
  flex-shrink: 0;
  justify-content: flex-end;
  margin-bottom: 6px;
}
.nurse-filter-panel.is-collapsed .nurse-filter-panel__toolbar {
  justify-content: center;
  margin-bottom: 0;
}
.nurse-filter-panel__body {
  flex: 1;
  min-height: 0;
  overflow: auto;
}
.nurse-filter-block {
  margin-bottom: 10px;
}
.nurse-filter-group {
  padding-left: 4px;
}
.nurse-filter-block__title {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}
.nurse-content-divider {
  background: var(--el-border-color-lighter);
  margin: 8px 0;
  width: 1px;
}
.nurse-main {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}
.nurse-patient-panel {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}
.nurse-search-bar {
  background: #f7f8fa;
  border-bottom: 1px solid var(--el-border-color-lighter);
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 8px;
}
.nurse-search-bar__row {
  align-items: center;
  display: flex;
  gap: 8px;
  min-width: 0;
}
.nurse-search-bar__keyword {
  flex: 1;
  min-width: 0;
}
.nurse-search-bar__refresh {
  flex-shrink: 0;
}
.nurse-search-bar__row--filters {
  align-items: center;
  gap: 8px;
}

.nurse-search-bar__admission {
  flex: 0 0 104px;
  min-width: 104px;
  width: 104px;
}

.nurse-search-bar__admission :deep(.el-select__wrapper) {
  min-height: 28px;
  padding-left: 8px;
  padding-right: 8px;
}

/** 任务分段：占满剩余宽度，与在科同高 */
.nurse-task-seg {
  background: #fff;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  display: flex;
  flex: 1;
  height: 28px;
  min-width: 0;
  overflow: hidden;
}

.nurse-task-seg__item {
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

.nurse-task-seg__item:last-child {
  border-right: 0;
}

.nurse-task-seg__item:hover:not(.is-active) {
  background: #f0f2f5;
  color: var(--el-color-primary);
}

.nurse-task-seg__item.is-active {
  background: var(--el-color-primary);
  color: #fff;
  font-weight: 600;
}

/** 今日入院：独立 AND 筛选，翡翠绿与任务分段区分 */
.nurse-today-toggle {
  align-items: center;
  background: #fff;
  border: 1px solid #a7f3d0;
  border-radius: 6px;
  color: #047857;
  cursor: pointer;
  display: inline-flex;
  flex: 0 0 auto;
  font-size: 12px;
  height: 28px;
  justify-content: center;
  line-height: 1;
  margin: 0;
  padding: 0 8px;
  transition:
    background-color 0.15s ease,
    border-color 0.15s ease,
    color 0.15s ease;
  white-space: nowrap;
}

.nurse-today-toggle:hover:not(.is-active) {
  background: #ecfdf5;
  border-color: #34d399;
  color: #047857;
}

.nurse-today-toggle.is-active {
  background: #059669;
  border-color: #059669;
  color: #fff;
  font-weight: 600;
}
.nurse-table {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}
.nurse-table__loading-placeholder {
  min-height: 320px;
}
.nurse-select-all {
  align-items: center;
  border-bottom: 1px solid var(--el-border-color-lighter);
  display: flex;
  flex-shrink: 0;
  gap: 8px;
  justify-content: space-between;
  padding: 4px 10px;
}
.nurse-select-all__count {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1;
}
.nurse-card-list {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 6px;
}
.nurse-patient-card {
  border: 1px solid #e5e7eb;
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  margin-bottom: 6px;
  min-height: 118px;
  padding: 6px 10px 5px;
  transition:
    background-color 0.2s ease,
    border-color 0.2s ease,
    box-shadow 0.2s ease;
}
.nurse-patient-card__line1,
.nurse-patient-card__line2 {
  align-items: center;
  display: flex;
  gap: 8px;
}
.nurse-patient-card__line1 {
  align-items: flex-start;
  border-bottom: 1px dashed #cdd5e1;
  display: flex;
  gap: 8px;
  margin-bottom: 4px;
  min-width: 0;
  padding: 4px 0 8px;
}
.nurse-patient-card__name-block {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}
.nurse-patient-card__name-row {
  align-items: center;
  display: flex;
  gap: 8px;
  min-width: 0;
}
.nurse-patient-card__sub-row {
  align-items: center;
  display: flex;
  font-size: 12px;
  justify-content: space-between;
  line-height: 1.35;
  min-width: 0;
}
.nurse-patient-card__status-group {
  align-items: center;
  display: inline-flex;
  flex-shrink: 0;
  gap: 6px;
  min-width: 0;
}
.nurse-patient-card__status {
  flex-shrink: 0;
  font-weight: 600;
}
.nurse-patient-card__status.is-registered {
  color: var(--el-color-info);
}
.nurse-patient-card__status.is-in-progress {
  color: var(--el-color-success);
}
.nurse-patient-card__status.is-on-hold,
.nurse-patient-card__status.is-pending {
  color: var(--el-color-warning);
}
.nurse-patient-card__status.is-completed {
  color: var(--el-color-primary);
}
.nurse-patient-card__status.is-discharged,
.nurse-patient-card__status.is-default {
  color: var(--el-text-color-secondary);
}
.nurse-patient-card__balance-wrap {
  align-items: flex-end;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  gap: 2px;
  margin-left: 8px;
  max-width: 148px;
}
.nurse-patient-card__balance-main {
  align-items: baseline;
  display: flex;
  gap: 4px;
}
.nurse-patient-card__balance-sub {
  color: var(--el-text-color-secondary);
  font-size: 11px;
  line-height: 1.2;
  max-width: 100%;
}
.nurse-patient-card__balance-label {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  font-weight: 400;
}
.nurse-patient-card__balance-value {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}
.nurse-patient-card__balance-value.is-danger {
  color: var(--el-color-danger);
}
.nurse-patient-card__balance-value.is-warning {
  color: var(--el-color-warning);
}
.nurse-patient-card__balance-value.is-success {
  color: var(--el-color-success);
}
.nurse-patient-card__balance-value.is-primary {
  color: var(--el-color-primary);
}
.nurse-patient-card__balance-value.is-normal {
  color: var(--el-text-color-regular);
}
.nurse-patient-card__name {
  color: var(--el-text-color-primary);
  flex-shrink: 0;
  font-size: 14px;
  font-weight: 700;
  line-height: 1.2;
}
.nurse-patient-card__today-badge {
  background: #d1fae5;
  border-radius: 4px;
  color: #047857;
  flex-shrink: 0;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.02em;
  line-height: 1;
  padding: 2px 5px;
}
.nurse-patient-card__level {
  color: #2563eb;
  flex-shrink: 1;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.35;
  max-width: 7em;
  min-width: 0;
}
.nurse-patient-card__meta {
  color: #6b7280;
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 400;
  margin-left: auto;
}
.nurse-patient-card__diag {
  align-items: center;
  color: #6b7280;
  display: flex;
  font-size: 12px;
  line-height: 1.35;
  margin: 2px 0;
  min-width: 0;
}
.nurse-patient-card__diag-label {
  flex-shrink: 0;
}
.nurse-patient-card__diag-text {
  flex: 1;
  min-width: 0;
}
.nurse-patient-card__line2 {
  color: #6b7280;
  font-size: 12px;
  justify-content: space-between;
  margin-top: auto;
  padding-top: 2px;
}
.nurse-patient-card__location {
  align-items: center;
  color: var(--el-text-color-primary);
  display: flex;
  flex: 1;
  font-weight: 600;
  gap: 4px;
}
.nurse-patient-card__location-sep {
  color: #9ca3af;
  font-weight: 400;
}
.nurse-patient-card__loc-ward,
.nurse-patient-card__loc-room {
  font-weight: 700;
}
.nurse-patient-card__bed {
  color: var(--el-color-primary);
  font-weight: 800;
}
.nurse-patient-card__bed.is-unassigned {
  color: #e6a23c;
  font-weight: 800;
}
.nurse-patient-card__tasks {
  align-items: center;
  display: flex;
  flex-shrink: 0;
  gap: 4px;
  justify-content: flex-end;
  margin-left: auto;
  text-align: right;
}
.nurse-patient-card__task {
  align-items: center;
  background: #f3f4f6;
  border-radius: 999px;
  color: #9ca3af;
  display: inline-flex;
  font-size: 11px;
  font-weight: 600;
  gap: 2px;
  line-height: 1;
  padding: 3px 7px;
}
.nurse-patient-card__task b {
  font-variant-numeric: tabular-nums;
  font-weight: 800;
}
.nurse-patient-card__audit.is-on {
  background: #fff7ed;
  box-shadow: inset 0 0 0 1px #fdba74;
  color: #9a3412;
}
.nurse-patient-card__audit.is-on b {
  color: #c2410c;
  font-size: 13px;
}
.nurse-patient-card__execute.is-on {
  background: #0284c7;
  box-shadow: none;
  color: #fff;
}
.nurse-patient-card__execute.is-on b {
  color: #fff;
  font-size: 13px;
}
.nurse-patient-card.is-pending-audit:not(.is-pending-execute) {
  background: linear-gradient(90deg, #fffbeb 0%, #fff 28%);
  box-shadow: inset 3px 0 0 #f59e0b;
}
.nurse-patient-card.is-pending-execute:not(.is-pending-audit) {
  background: linear-gradient(90deg, #f0f9ff 0%, #fff 28%);
  box-shadow: inset 3px 0 0 #0284c7;
}
.nurse-patient-card.is-pending-audit.is-pending-execute {
  background: linear-gradient(90deg, #f0f9ff 0%, #fff 28%);
  box-shadow: inset 3px 0 0 #0284c7;
}
.nurse-patient-card.is-today-admission:not(.is-pending-audit):not(.is-pending-execute) {
  background: linear-gradient(90deg, #ecfdf5 0%, #fff 32%);
  border-color: #a7f3d0;
  box-shadow: inset 3px 0 0 #10b981;
}
.nurse-patient-card:hover {
  background: rgb(249 250 251 / 50%);
  border-color: rgb(59 130 246 / 30%);
}
.nurse-patient-card.is-pending-audit:hover:not(.is-pending-execute) {
  background: linear-gradient(90deg, #fffbeb 0%, rgb(249 250 251 / 80%) 40%);
  box-shadow: inset 3px 0 0 #f59e0b;
}
.nurse-patient-card.is-pending-execute:hover:not(.is-pending-audit),
.nurse-patient-card.is-pending-audit.is-pending-execute:hover {
  background: linear-gradient(90deg, #f0f9ff 0%, rgb(249 250 251 / 80%) 40%);
  box-shadow: inset 3px 0 0 #0284c7;
}
.nurse-patient-card.is-today-admission:hover:not(.is-pending-audit):not(.is-pending-execute) {
  background: linear-gradient(90deg, #ecfdf5 0%, rgb(249 250 251 / 80%) 40%);
  border-color: #6ee7b7;
  box-shadow: inset 3px 0 0 #10b981;
}
.nurse-patient-card.is-selected {
  background: rgb(59 130 246 / 5%);
  border-color: var(--el-color-primary);
  box-shadow: 0 1px 2px rgb(15 23 42 / 8%);
}
.nurse-patient-card.is-selected.is-pending-audit:not(.is-pending-execute) {
  background: linear-gradient(90deg, #fffbeb 0%, rgb(59 130 246 / 6%) 40%);
  box-shadow:
    inset 3px 0 0 #f59e0b,
    0 1px 2px rgb(15 23 42 / 8%);
}
.nurse-patient-card.is-selected.is-pending-execute:not(.is-pending-audit),
.nurse-patient-card.is-selected.is-pending-audit.is-pending-execute {
  background: linear-gradient(90deg, #f0f9ff 0%, rgb(59 130 246 / 6%) 40%);
  box-shadow:
    inset 3px 0 0 #0284c7,
    0 1px 2px rgb(15 23 42 / 8%);
}
.nurse-patient-card.is-selected.is-today-admission:not(.is-pending-audit):not(.is-pending-execute) {
  background: linear-gradient(90deg, #ecfdf5 0%, rgb(59 130 246 / 6%) 40%);
  border-color: var(--el-color-primary);
  box-shadow:
    inset 3px 0 0 #10b981,
    0 1px 2px rgb(15 23 42 / 8%);
}

.nurse-patient-card--draggable {
  cursor: grab;
}

.nurse-patient-card--draggable:active {
  cursor: grabbing;
}
</style>
