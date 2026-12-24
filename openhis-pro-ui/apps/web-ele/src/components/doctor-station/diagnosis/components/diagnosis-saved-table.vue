<script setup lang="ts">
import type {
  DiagnosisOptionDto,
  EncounterDiagnosisRowDto,
  OpspFilingDiagnosisRowDto,
} from '#/api/doctor-station/diagnosis.types';

import { computed } from 'vue';

import { ElButton, ElOption, ElSelect, ElTable, ElTableColumn, ElTag } from 'element-plus';

import type { DoctorStationDiagnosisScope } from '../services/encounter-diagnosis.service';

import {
  FALLBACK_OUTPATIENT_DIAGNOSIS_MEDICAL_TYPE_OPTIONS,
  GENERAL_OUTPATIENT_MEDICAL_TYPE_CODE,
  isChronicMedicalTypeCode,
  resolveChronicMedicalTypeTag,
  resolveOpspFilingPeriod,
} from '#/utils/chronic-medical-type';

import {
  formatDiagnosisYbNoDisplay,
  hasDiagnosisYbNo,
} from '../services/tcm-diagnosis-display';

defineOptions({ name: 'DiagnosisSavedTable' });

const props = defineProps<{
  rows: EncounterDiagnosisRowDto[];
  stationScope?: DoctorStationDiagnosisScope;
  iptDiseaseTypeOptions?: DiagnosisOptionDto[];
  /** 门诊：诊断类型（医保医疗类别）下拉 */
  medicalTypeOptions?: DiagnosisOptionDto[];
  /** 门诊慢特病备案，用于回填病种开始/结束时间 */
  opspFilingList?: OpspFilingDiagnosisRowDto[] | null;
  /** 正在切换主诊的就诊诊断行主键 */
  switchingMainId?: string;
}>();

const emit = defineEmits<{
  'add-click': [];
  remove: [row: EncounterDiagnosisRowDto];
  'ipt-type-change': [row: EncounterDiagnosisRowDto, code: string | undefined];
  /** 门诊：诊断类型（普通门诊/门诊慢病等）变更 */
  'medical-type-change': [row: EncounterDiagnosisRowDto, code: string | undefined];
  /** 住院：按展示列表整体顺序上移/下移 */
  move: [row: EncounterDiagnosisRowDto, direction: 'down' | 'up'];
  /** 点击非主诊「主」标签：切换主诊断 */
  'switch-main': [row: EncounterDiagnosisRowDto];
}>();

const isInpatient = computed(() => props.stationScope === 'inpatient');

/** 当前列表含慢特病时才出病种起止列 */
const showOpspPeriodColumns = computed(
  () =>
    !isInpatient.value &&
    (props.rows ?? []).some((row) => isChronicMedicalTypeCode(row.medicalTypeCode)),
);

/** 住院西医落国临：列头「国临码」；门诊仍「诊断编码」 */
const codeColumnLabel = computed(() => (isInpatient.value ? '国临码' : '诊断编码'));

/** 慢特病行对齐备案日期；其它行与未匹配备案显示「—」 */
function opspPeriodText(row: EncounterDiagnosisRowDto, which: 'begin' | 'end'): string {
  const period = resolveOpspFilingPeriod(
    {
      medicalTypeCode: row.medicalTypeCode,
      conditionDefinitionId: row.conditionDefinitionId,
      conditionCode: row.conditionCode,
      ybNo: row.ybNo,
      conditionDefinitionName: row.conditionDefinitionName,
    },
    props.opspFilingList,
  );
  const text = which === 'begin' ? period.beginDate : period.endDate;
  return text || '—';
}

/** 主诊永远排第一，其余保持相对顺序 */
function sortMainFirst(rows: EncounterDiagnosisRowDto[]): EncounterDiagnosisRowDto[] {
  const mains: EncounterDiagnosisRowDto[] = [];
  const others: EncounterDiagnosisRowDto[] = [];
  for (const row of rows) {
    if (Number(row.mainDiagnosisFlag) === 1) {
      mains.push(row);
    } else {
      others.push(row);
    }
  }
  return [...mains, ...others];
}

/** 行是否当前主诊 */
function isMainRow(row: EncounterDiagnosisRowDto): boolean {
  return Number(row.mainDiagnosisFlag) === 1;
}

/** 行切换主诊中 */
function isSwitchingMainRow(row: EncounterDiagnosisRowDto): boolean {
  const id = String(row.encounterDiagnosisId ?? '').trim();
  return Boolean(id) && id === String(props.switchingMainId ?? '').trim();
}

/** 主诊标签点击：非主诊时通知父级切换 */
function onMainTagClick(row: EncounterDiagnosisRowDto) {
  if (isMainRow(row) || props.switchingMainId) return;
  emit('switch-main', row);
}

/** 在完整展示列表中的下标（医疗类别分组不影响全局排序语义） */
function resolveRowIndex(row: EncounterDiagnosisRowDto): number {
  const groupKey = String(row.tcmSyndromeGroup ?? '').trim();
  if (groupKey) {
    return (props.rows ?? []).findIndex(
      (item) => String(item.tcmSyndromeGroup ?? '').trim() === groupKey,
    );
  }
  const edId = String(row.encounterDiagnosisId ?? '').trim();
  if (edId) {
    return (props.rows ?? []).findIndex(
      (item) => String(item.encounterDiagnosisId ?? '').trim() === edId,
    );
  }
  const defId = String(row.conditionDefinitionId ?? '').trim();
  return (props.rows ?? []).findIndex(
    (item) => String(item.conditionDefinitionId ?? '').trim() === defId,
  );
}

/** 是否可上移（非首行） */
function canMoveUp(row: EncounterDiagnosisRowDto): boolean {
  return resolveRowIndex(row) > 0;
}

/** 是否可下移（非末行） */
function canMoveDown(row: EncounterDiagnosisRowDto): boolean {
  const idx = resolveRowIndex(row);
  return idx >= 0 && idx < (props.rows?.length ?? 0) - 1;
}

/** 医疗类别展示名（与 YbMedType 常用码对齐；未知码回落码值） */
const MEDICAL_TYPE_LABELS: Record<string, string> = {
  '11': '普通门诊',
  '12': '门诊挂号',
  '13': '急诊',
  '14': '门诊慢特病',
  '15': '特药',
  '16': '中医特色门诊',
  '21': '普通住院',
  '22': '外伤住院',
  '23': '转外诊治住院',
  '24': '急诊转住院',
  '25': '异地住院',
  '26': '单病种住院',
  '28': '日间手术',
  '52': '生育住院',
  '81': '意外伤害门诊',
  '140104': '门诊慢病',
  '140201': '门诊特病',
  '2114': '舒缓疗护住院',
  '990404': '门诊特检特治',
};

const MEDICAL_TYPE_SORT: Record<string, number> = {
  '21': 1,
  '11': 2,
  '13': 3,
  '24': 4,
  '22': 5,
  '25': 6,
  '26': 7,
  '28': 8,
  '52': 9,
  '14': 10,
  '140104': 11,
  '140201': 12,
  '16': 13,
  '15': 14,
  '12': 15,
  '81': 16,
};

type MedicalTypeGroup = {
  key: string;
  label: string;
  rows: EncounterDiagnosisRowDto[];
};

/** 空码与后端保存默认一致：住院→21，门诊→11 */
function resolveMedicalTypeKey(row: EncounterDiagnosisRowDto): string {
  const code = String(row.medicalTypeCode ?? '').trim();
  if (code) return code;
  return isInpatient.value ? '21' : GENERAL_OUTPATIENT_MEDICAL_TYPE_CODE;
}

function resolveMedicalTypeLabel(code: string): string {
  const name = MEDICAL_TYPE_LABELS[code];
  return name ? `医疗类别：${name}` : `医疗类别：${code}`;
}

/** 诊断名旁角标：慢 / 特 / 慢特 */
function medicalTypeTagOf(row: EncounterDiagnosisRowDto): string {
  return resolveChronicMedicalTypeTag(row.medicalTypeCode);
}

/** 按医疗类别分组；仅一种类别时不分组展示；组内主诊置顶 */
const medicalTypeGroups = computed<MedicalTypeGroup[]>(() => {
  const bucket = new Map<string, EncounterDiagnosisRowDto[]>();
  for (const row of props.rows ?? []) {
    const key = resolveMedicalTypeKey(row);
    const list = bucket.get(key);
    if (list) {
      list.push(row);
    } else {
      bucket.set(key, [row]);
    }
  }
  return [...bucket.entries()]
    .map(([key, rows]) => ({
      key,
      label: resolveMedicalTypeLabel(key),
      rows: sortMainFirst(rows),
    }))
    .sort((a, b) => {
      const sa = MEDICAL_TYPE_SORT[a.key] ?? 100;
      const sb = MEDICAL_TYPE_SORT[b.key] ?? 100;
      if (sa !== sb) return sa - sb;
      return a.key.localeCompare(b.key);
    });
});

const shouldGroupByMedicalType = computed(() => medicalTypeGroups.value.length > 1);

/** 单类别时仍用原列表（主诊置顶）；多类别时按组渲染 */
const displayGroups = computed<MedicalTypeGroup[]>(() => {
  if (!shouldGroupByMedicalType.value) {
    return [
      {
        key: 'all',
        label: '',
        rows: sortMainFirst(props.rows ?? []),
      },
    ];
  }
  return medicalTypeGroups.value;
});

function rowKeyOf(row: EncounterDiagnosisRowDto) {
  return (
    row.tcmSyndromeGroup?.trim() ||
    row.encounterDiagnosisId ||
    row.conditionDefinitionId ||
    row.conditionDefinitionName ||
    ''
  );
}

function onIptTypeSelectChange(
  row: EncounterDiagnosisRowDto,
  val: string | number | boolean | undefined,
) {
  const code = val === undefined || val === null || val === '' ? undefined : String(val);
  emit('ipt-type-change', row, code);
}

/** 门诊诊断类型（医疗类别）当前选中码；空码回落普通门诊 */
function resolveMedicalTypeSelectValue(row: EncounterDiagnosisRowDto): string {
  const code = String(row.medicalTypeCode ?? '').trim();
  return code || GENERAL_OUTPATIENT_MEDICAL_TYPE_CODE;
}

/** 门诊诊断类型下拉：后端选项优先，缺省用兜底；当前码不在列表时补一项以免空白 */
function resolveMedicalTypeSelectOptions(row: EncounterDiagnosisRowDto): DiagnosisOptionDto[] {
  const backend = (props.medicalTypeOptions ?? []).filter((opt) =>
    Boolean(String(opt.value ?? '').trim()),
  );
  const base = backend.length > 0 ? backend : FALLBACK_OUTPATIENT_DIAGNOSIS_MEDICAL_TYPE_OPTIONS;
  const current = resolveMedicalTypeSelectValue(row);
  if (base.some((opt) => String(opt.value ?? '').trim() === current)) {
    return base;
  }
  const extraLabel = MEDICAL_TYPE_LABELS[current] ?? current;
  return [...base, { value: current, label: extraLabel }];
}

/** 门诊：诊断类型变更后通知父级保存 */
function onMedicalTypeSelectChange(
  row: EncounterDiagnosisRowDto,
  val: string | number | boolean | undefined,
) {
  const code = val === undefined || val === null || val === '' ? undefined : String(val);
  emit('medical-type-change', row, code);
}

/** 空单元格统一 — */
function cellText(value: unknown): string {
  const text = String(value ?? '').trim();
  return text || '—';
}
</script>

<template>
  <!-- 工作站诊断：工具条左缘与表左缘对齐（非标准 L2 工具条内边距） -->
  <section class="diagnosis-l2-shell">
    <div class="diagnosis-l2-shell__toolbar">
      <ElButton type="primary" @click="emit('add-click')">新增诊断</ElButton>
    </div>

    <div
      class="diagnosis-l2-shell__groups"
      :class="{ 'is-flat': !shouldGroupByMedicalType }"
    >
      <div
        v-for="group in displayGroups"
        :key="group.key"
        class="diagnosis-l2-group"
        :class="{ 'is-flat': !shouldGroupByMedicalType }"
      >
        <div v-if="shouldGroupByMedicalType" class="diagnosis-l2-group__title">
          {{ group.label }}
          <span class="diagnosis-l2-group__count">{{ group.rows.length }}</span>
        </div>
        <div class="diagnosis-l2-shell__table" :class="{ 'is-flex': !shouldGroupByMedicalType }">
          <ElTable
            :data="group.rows"
            :row-key="rowKeyOf"
            border
            stripe
            height="100%"
            class="diagnosis-l2-table"
            empty-text="暂无诊断"
          >
            <ElTableColumn type="index" label="#" width="52" align="center" header-align="center" />
            <ElTableColumn
              prop="conditionCode"
              :label="codeColumnLabel"
              width="160"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.conditionCode) }}
              </template>
            </ElTableColumn>
            <ElTableColumn prop="ybNo" label="医保码" width="160" show-overflow-tooltip>
              <template #default="{ row }">
                <span :class="{ 'is-yb-missing': !hasDiagnosisYbNo(row.ybNo) }">
                  {{ formatDiagnosisYbNoDisplay(row.ybNo) }}
                </span>
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="conditionDefinitionName"
              label="诊断名称"
              min-width="200"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                <span class="dx-name-cell">
                  <span class="dx-name-cell__text">
                    {{ cellText(row.conditionDefinitionName) }}
                  </span>
                  <span v-if="medicalTypeTagOf(row)" class="dx-chronic-tag">
                    {{ medicalTypeTagOf(row) }}
                  </span>
                </span>
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="diagnosisKindText"
              label="类别"
              width="100"
              align="center"
              header-align="center"
            >
              <template #default="{ row }">
                {{ cellText(row.diagnosisKindText) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              v-if="isInpatient"
              prop="iptDiseaseTypeCode"
              label="诊断类型"
              width="168"
              align="center"
              header-align="center"
            >
              <template #default="{ row }">
                <ElSelect
                  :model-value="row.iptDiseaseTypeCode ?? ''"
                  clearable
                  filterable
                  placeholder="选择诊断类型"
                  class="w-full"
                  @change="(val) => onIptTypeSelectChange(row, val)"
                >
                  <ElOption
                    v-for="opt in props.iptDiseaseTypeOptions ?? []"
                    :key="opt.value ?? opt.label"
                    :label="opt.label ?? opt.value"
                    :value="opt.value ?? ''"
                  />
                </ElSelect>
              </template>
            </ElTableColumn>
            <template v-else>
              <ElTableColumn
                prop="medicalTypeCode"
                label="诊断类型"
                width="168"
                align="center"
                header-align="center"
              >
                <template #default="{ row }">
                  <ElSelect
                    :model-value="resolveMedicalTypeSelectValue(row)"
                    filterable
                    placeholder="选择诊断类型"
                    class="w-full"
                    @change="(val) => onMedicalTypeSelectChange(row, val)"
                  >
                    <ElOption
                      v-for="opt in resolveMedicalTypeSelectOptions(row)"
                      :key="opt.value ?? opt.label"
                      :label="opt.label ?? opt.value"
                      :value="opt.value ?? ''"
                    />
                  </ElSelect>
                </template>
              </ElTableColumn>
              <ElTableColumn
                v-if="showOpspPeriodColumns"
                prop="diseBeginDate"
                label="病种开始时间"
                width="128"
                align="center"
                header-align="center"
              >
                <template #default="{ row }">
                  {{ opspPeriodText(row, 'begin') }}
                </template>
              </ElTableColumn>
              <ElTableColumn
                v-if="showOpspPeriodColumns"
                prop="diseEndDate"
                label="病种结束时间"
                width="128"
                align="center"
                header-align="center"
              >
                <template #default="{ row }">
                  {{ opspPeriodText(row, 'end') }}
                </template>
              </ElTableColumn>
            </template>
            <ElTableColumn
              prop="mainDiagnosisFlag"
              label="主诊"
              width="72"
              align="center"
              header-align="center"
            >
              <template #default="{ row }">
                <button
                  type="button"
                  class="dx-main-tag-btn"
                  :class="{
                    'is-main': isMainRow(row),
                    'is-loading': isSwitchingMainRow(row),
                  }"
                  :disabled="Boolean(props.switchingMainId) && !isSwitchingMainRow(row)"
                  :title="isMainRow(row) ? '当前主诊断' : '点击设为主诊断'"
                  @click="onMainTagClick(row)"
                >
                  <ElTag
                    effect="dark"
                    :type="isMainRow(row) ? 'primary' : 'info'"
                    class="dx-main-tag"
                    :class="{ 'is-main': isMainRow(row) }"
                  >
                    主
                  </ElTag>
                </button>
              </template>
            </ElTableColumn>
            <ElTableColumn
              label="操作"
              :width="isInpatient ? 200 : 100"
              align="center"
              header-align="center"
              fixed="right"
            >
              <template #default="{ row }">
                <template v-if="isInpatient">
                  <ElButton
                    link
                    type="primary"
                    :disabled="!canMoveUp(row)"
                    @click="emit('move', row, 'up')"
                  >
                    上移
                  </ElButton>
                  <ElButton
                    link
                    type="primary"
                    :disabled="!canMoveDown(row)"
                    @click="emit('move', row, 'down')"
                  >
                    下移
                  </ElButton>
                </template>
                <ElButton link type="danger" @click="emit('remove', row)">删除</ElButton>
              </template>
            </ElTableColumn>
          </ElTable>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.diagnosis-l2-shell {
  --l2-line: #b0b5bf;
  --l2-table-header-bg: #f5f7fa;
  --l2-table-header-color: #303133;
  --l2-table-row-pad-y: 5px;

  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  min-width: 0;
  overflow: hidden;
  background: #fff;
}

.diagnosis-l2-shell__toolbar {
  display: flex;
  flex-shrink: 0;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  /* 工作站特例：左右 0，与表左缘齐平 */
  padding: 8px 0;
  background: #fff;
}

.diagnosis-l2-shell__toolbar :deep(.el-button:not(.el-button--primary):not(.el-button--danger)) {
  border-color: var(--l2-line);
}

.diagnosis-l2-shell__groups {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 12px;
  min-height: 0;
  padding: 0;
  overflow: auto;
}

.diagnosis-l2-shell__groups.is-flat {
  gap: 0;
  overflow: hidden;
}

.diagnosis-l2-group {
  flex-shrink: 0;
}

.diagnosis-l2-group.is-flat {
  display: flex;
  flex: 1;
  flex-direction: column;
  flex-shrink: 1;
  min-height: 0;
}

.diagnosis-l2-group__title {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 10px 12px 0;
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
}

.diagnosis-l2-group__count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 10px;
  background: var(--el-fill-color);
  color: var(--el-text-color-primary);
  font-size: 12px;
  font-weight: 500;
}

.diagnosis-l2-shell__table {
  min-height: 200px;
  min-width: 0;
  overflow: hidden;
  background: #fff;
}

.diagnosis-l2-shell__table.is-flex {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

.diagnosis-l2-shell__table.is-flex :deep(.diagnosis-l2-table) {
  flex: 1;
}

.diagnosis-l2-table {
  --el-table-border-color: var(--l2-line);
  --el-table-header-bg-color: var(--l2-table-header-bg);
  --el-table-header-text-color: var(--l2-table-header-color);
  --el-table-bg-color: #fff;
  --el-table-tr-bg-color: #fff;
  width: 100%;
  background: #fff;
}

.diagnosis-l2-table :deep(th.el-table__cell),
.diagnosis-l2-table :deep(.el-table__header th) {
  background-color: var(--l2-table-header-bg) !important;
  color: var(--l2-table-header-color) !important;
  font-weight: 600;
}

.diagnosis-l2-table :deep(td.el-table__cell),
.diagnosis-l2-table :deep(th.el-table__cell) {
  padding-top: var(--l2-table-row-pad-y);
  padding-bottom: var(--l2-table-row-pad-y);
  border-color: var(--l2-line) !important;
}

.diagnosis-l2-table :deep(.el-table--border .el-table__inner-wrapper::after),
.diagnosis-l2-table :deep(.el-table--border::before),
.diagnosis-l2-table :deep(.el-table--border::after),
.diagnosis-l2-table :deep(.el-table__border-left-patch) {
  background-color: var(--l2-line) !important;
}

.diagnosis-l2-table :deep(.el-table__body tr:hover > td.el-table__cell) {
  background-color: color-mix(in srgb, var(--el-color-primary) 6%, #fff) !important;
}

.diagnosis-l2-table :deep(.el-table__body tr.current-row > td.el-table__cell) {
  background-color: color-mix(in srgb, var(--el-color-primary) 12%, #fff) !important;
  box-shadow: none !important;
}

.diagnosis-l2-table :deep(.el-select__wrapper) {
  box-shadow: 0 0 0 1px var(--l2-line) inset !important;
}

.diagnosis-l2-table :deep(.el-select__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset !important;
}

.diagnosis-l2-table :deep(.el-select__wrapper.is-focused) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.is-yb-missing {
  color: var(--el-color-danger);
}

.dx-main-tag-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin: 0;
  padding: 0;
  border: none;
  background: transparent;
  cursor: pointer;
  line-height: 1;
}

.dx-main-tag-btn.is-main {
  cursor: default;
}

.dx-main-tag-btn:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.dx-main-tag:not(.is-main) {
  background: var(--el-fill-color);
  border-color: var(--l2-line);
  color: var(--el-text-color-primary);
}

.dx-main-tag-btn:not(.is-main):not(:disabled):hover .dx-main-tag {
  background: var(--el-color-primary-light-7);
  border-color: var(--el-color-primary-light-5);
  color: var(--el-color-primary);
}

.dx-name-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  min-width: 0;
}

.dx-name-cell__text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dx-chronic-tag {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 18px;
  padding: 0 4px;
  border: 1.5px solid var(--el-color-primary);
  border-radius: 3px;
  background: transparent;
  color: var(--el-color-primary);
  font-size: 11px;
  font-weight: 700;
  line-height: 1;
}
</style>
